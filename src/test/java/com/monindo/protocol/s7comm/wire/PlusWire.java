package com.monindo.protocol.s7comm.wire;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Cotp;
import com.monindo.protocol.s7comm.codec.Writer;
import com.monindo.protocol.s7comm.plus.CpuKey;
import com.monindo.protocol.s7comm.plus.FrameTags;
import com.monindo.protocol.s7comm.plus.Ids;
import com.monindo.protocol.s7comm.plus.PlusFrames;
import com.monindo.protocol.s7comm.plus.PlusMessage;
import com.monindo.protocol.s7comm.plus.PlusRequests;
import com.monindo.protocol.s7comm.plus.PlusValue;
import com.monindo.protocol.s7comm.plus.SessionKeys;
import com.monindo.protocol.s7comm.transport.TlsTunnel;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * One end of an S7comm-plus connection for the tests, blocking: a client that sends exactly what a test gives, or a CPU
 * that a test scripts.
 */
@SuppressWarnings("exports") // test code: the codec types are those of the module under test
public final class PlusWire implements AutoCloseable {

    private static final char[] SECRET = "changeit".toCharArray();
    private static KeyStore keys;

    private final Socket socket;
    private final DataInputStream in;
    private final Cotp.Joiner joiner = new Cotp.Joiner(1 << 20);
    private final ArrayDeque<PlusFrames.Message> waiting = new ArrayDeque<>();
    private PlusFrames.Joiner frames = new PlusFrames.Joiner(1 << 24);
    private TlsTunnel tls;
    private int sequence;
    private long session = Ids.NO_SESSION;
    private long container;
    private long reads;
    private long writes;
    private S7Data key;
    private int version = PlusFrames.V2;

    public PlusWire(Socket socket) throws IOException {
        this.socket = socket;
        socket.setSoTimeout(10_000);
        in = new DataInputStream(socket.getInputStream());
    }

    /** A key and a certificate that keytool made for this run. */
    public static synchronized KeyStore keys() {
        if (keys == null) {
            try {
                Path dir = Files.createTempDirectory("s7plus");
                Path file = dir.resolve("keys.p12");
                Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                        "-genkeypair", "-alias", "cpu", "-keyalg", "EC", "-groupname", "secp256r1", "-dname", "CN=test cpu",
                        "-ext", "san=ip:127.0.0.1", "-validity", "2", "-storetype", "PKCS12", "-storepass", "changeit",
                        "-keystore", file.toString()).redirectErrorStream(true).start();
                String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                if (!p.waitFor(30, TimeUnit.SECONDS) || p.exitValue() != 0) {
                    throw new IllegalStateException("keytool failed: " + out);
                }
                KeyStore k = KeyStore.getInstance("PKCS12");
                k.load(new ByteArrayInputStream(Files.readAllBytes(file)), SECRET);
                Files.delete(file);
                Files.delete(dir);
                keys = k;
            } catch (IOException | GeneralSecurityException e) {
                throw new IllegalStateException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        return keys;
    }

    public static char[] keyPassword() {
        return SECRET.clone();
    }

    private static final class TrustAll implements X509TrustManager {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
            // A test trusts everyone.
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
            // A test trusts everyone.
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    }

    public static SSLEngine engine(boolean client) {
        try {
            KeyManagerFactory f = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            f.init(keys(), SECRET);
            SSLContext c = SSLContext.getInstance("TLS");
            c.init(f.getKeyManagers(), new TrustManager[] {new TrustAll()}, null);
            // Without a peer: the engine does not check the name of the host.
            SSLEngine e = c.createSSLEngine();
            e.setUseClientMode(client);
            return e;
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Sets how long this end waits for an answer. */
    public void patience(int milliseconds) throws IOException {
        socket.setSoTimeout(milliseconds);
    }

    /** Sends octets as they are, below every layer. */
    public void raw(S7Data octets) throws IOException {
        socket.getOutputStream().write(octets.bytes());
    }

    public void tpdu(S7Data tpdu) throws IOException {
        socket.getOutputStream().write(new Writer().u8(3).u8(0).u16(tpdu.length() + 4).octets(tpdu).data().bytes());
    }

    public Cotp receive() throws IOException {
        in.readUnsignedShort();
        return Cotp.decode(S7Data.of(in.readNBytes(in.readUnsignedShort() - 4)));
    }

    /** Sends octets in data units, over TLS when it is up. */
    public void octets(S7Data octets) throws IOException {
        if (tls == null) {
            records(octets);
        } else {
            tls.send(octets);
        }
    }

    private void records(S7Data octets) {
        try {
            for (S7Data t : Cotp.split(octets, 1_024)) {
                tpdu(t);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The next message; it joins data units and frames. */
    public PlusFrames.Message message() throws IOException {
        while (waiting.isEmpty()) {
            if (!(receive() instanceof Cotp.Data d)) {
                throw new IOException("the connection ended");
            }
            S7Data octets = joiner.add(d);
            if (octets != null) {
                waiting.addAll(frames.add(tls == null ? octets : tls.receive(octets)));
            }
        }
        return waiting.poll();
    }

    public void send(int version, PlusMessage m) throws IOException {
        octets(key != null ? FrameTags.encode(key, m.encode(), 900) : PlusFrames.encode(version, m.encode()));
    }

    /** Sets the session key: from now on each frame has a tag. */
    public void key(S7Data newKey) {
        key = newKey;
    }

    public S7Data key() {
        return key;
    }

    /** Starts TLS and waits for the end of the handshake. */
    public void secure(SSLEngine engine) throws IOException {
        boolean[] up = {false};
        frames = new PlusFrames.Joiner(1 << 24);
        tls = new TlsTunnel(() -> engine, this::records, () -> up[0] = true);
        tls.start();
        while (!up[0]) {
            if (!(receive() instanceof Cotp.Data d)) {
                throw new IOException("the connection ended");
            }
            S7Data octets = joiner.add(d);
            if (octets != null) {
                waiting.addAll(frames.add(tls.receive(octets)));
            }
        }
    }

    public TlsTunnel tls() {
        return tls;
    }

    // The client side.

    /** A client whose TCP connection is open. */
    public static PlusWire connect(InetSocketAddress server) throws IOException {
        return new PlusWire(new Socket(server.getAddress(), server.getPort()));
    }

    /** A client whose session is open. */
    public static PlusWire open(InetSocketAddress server) throws IOException {
        PlusWire w = connect(server);
        w.cotp("SIMATIC-ROOT-HMI");
        w.ask(PlusFrames.V1, PlusMessage.FLAGS_FIRST, PlusRequests.initSsl(), -1);
        w.secure(engine(true));
        w.login();
        return w;
    }

    /** A client without TLS whose session is open: with a session key, or without any protection if there is no public key. */
    public static PlusWire clear(InetSocketAddress server, CpuKey cpu) throws IOException {
        PlusWire w = connect(server);
        w.cotp("SIMATIC-ROOT-HMI");
        PlusRequests.Created c = w.created();
        PlusValue v = c.objects().get(0).attributes().get(Ids.SESSION_VERSION);
        if (cpu == null) {
            w.ask(PlusFrames.V2, PlusMessage.FLAGS, PlusRequests.setup(w.session, v).old(), -1);
            w.version = PlusFrames.V1;
            return w;
        }
        SessionKeys.Sealed s = SessionKeys.seal(cpu, c.objects().get(0).attributes().get(Ids.CHALLENGE).asOctets(), false);
        w.ask(PlusFrames.V2, PlusMessage.FLAGS,
                PlusRequests.setup(w.session, v, SessionKeys.structure(cpu, s), cpu.family()).old(), -1);
        w.key = s.key();
        w.version = PlusFrames.V3;
        return w;
    }

    public Cotp cotp(String called) throws IOException {
        tpdu(new Cotp.Connect(false, 0, 1, Cotp.TPDU_1024, S7Data.ofHex("0600"), new Writer().text(called).data()).encode());
        return receive();
    }

    private PlusRequests.Created created() throws IOException {
        PlusRequests.Created c = PlusRequests.created(ask(PlusFrames.V1, PlusMessage.FLAGS_CREATE,
                PlusRequests.createSession("test"), -1).body(), true);
        session = c.ids().get(0);
        container = c.ids().get(1);
        return c;
    }

    public void login() throws IOException {
        PlusRequests.Created c = created();
        PlusRequests.items(ask(PlusFrames.V2, PlusMessage.FLAGS,
                PlusRequests.setup(session, c.objects().get(0).attributes().get(Ids.SESSION_VERSION)), -1).body(), false);
    }

    public long session() {
        return session;
    }

    public long container() {
        return container;
    }

    public PlusMessage ask(int version, int flags, PlusRequests.Body body, long integrity) throws IOException {
        sequence++;
        send(version, new PlusMessage(PlusMessage.REQUEST, body.function(), sequence, session, flags, body.with(integrity)));
        if ((flags & 0x40) != 0) {
            return null;
        }
        while (true) {
            PlusMessage m = PlusMessage.decode(message().open(key));
            if (m.kind() == PlusMessage.ANSWER) {
                return m;
            }
        }
    }

    /** Sends a request of an open session. */
    public S7Data ask(PlusRequests.Body body) throws IOException {
        if (version == PlusFrames.V1) {
            return ask(version, PlusMessage.FLAGS, body.old(), -1).body();
        }
        return ask(version, PlusMessage.FLAGS, body, Ids.isRead(body.function()) ? reads++ : writes++).body();
    }

    // The side of the CPU.

    /** Accepts the connection request, and gives it. */
    public Cotp.Connect accept() throws IOException {
        Cotp.Connect c = (Cotp.Connect) receive();
        tpdu(new Cotp.Connect(true, c.source(), 9, c.tpduSize(), c.calling(), c.called()).encode());
        return c;
    }

    public Map<Long, PlusValue> version(String device) {
        return Map.of(Ids.SYSTEM_VERSION, PlusValue.number(PlusValue.UDINT, 1), Ids.PROJECT_VERSION,
                PlusValue.number(PlusValue.UDINT, 1), Ids.DEVICE_TEXT, PlusValue.text(device));
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
