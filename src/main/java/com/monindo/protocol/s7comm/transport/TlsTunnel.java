package com.monindo.protocol.s7comm.transport;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Writer;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLEngineResult.HandshakeStatus;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSession;

/**
 * TLS whose records travel in the messages of another protocol. The caller gives the records that arrive and sends the
 * records that this class makes. Loop thread only: the work of the handshake runs there too.
 */
public final class TlsTunnel {

    private static final int RECORD_HEADER = 5;
    private static final int LONGEST_RECORD = 16_384 + 2_048 + RECORD_HEADER;

    private final SSLEngine engine;
    private final Consumer<S7Data> records;
    private final Runnable established;
    private ByteBuffer out;
    private ByteBuffer clear;
    private S7Data rest = S7Data.empty();
    private boolean done;

    /**
     * A tunnel.
     *
     * @param engines     gives the engine of this tunnel, ready for the handshake
     * @param records     sends records to the peer
     * @param established runs once, when the handshake is over
     */
    public TlsTunnel(Supplier<SSLEngine> engines, Consumer<S7Data> records, Runnable established) {
        this.engine = engines.get();
        this.records = records;
        this.established = established;
        this.out = ByteBuffer.allocate(engine.getSession().getPacketBufferSize());
        this.clear = ByteBuffer.allocate(engine.getSession().getApplicationBufferSize());
    }

    /**
     * Starts the handshake.
     *
     * @throws SSLException if it cannot start
     */
    public void start() throws SSLException {
        engine.beginHandshake();
        advance();
    }

    /**
     * Encrypts and sends octets.
     *
     * @param octets the octets
     * @throws SSLException if the session is not established yet, or if it ended
     */
    public void send(S7Data octets) throws SSLException {
        if (!done) {
            // Before the end of the handshake the engine takes no data: the loop below would never end.
            throw new SSLException("the TLS session is not established");
        }
        ByteBuffer in = ByteBuffer.wrap(octets.bytes());
        Writer w = new Writer();
        while (in.hasRemaining()) {
            wrap(in, w);
        }
        records.accept(w.data());
    }

    private void wrap(ByteBuffer in, Writer w) throws SSLException {
        out.clear();
        SSLEngineResult r = engine.wrap(in, out);
        if (r.getStatus() == SSLEngineResult.Status.BUFFER_OVERFLOW) {
            out = ByteBuffer.allocate(engine.getSession().getPacketBufferSize());
            return;
        }
        if (r.getStatus() == SSLEngineResult.Status.CLOSED && r.bytesProduced() == 0) {
            throw new SSLException("the TLS session ended");
        }
        out.flip();
        byte[] b = new byte[out.remaining()];
        out.get(b);
        w.octets(S7Data.of(b));
    }

    /**
     * Takes octets of the peer.
     *
     * @param octets the octets: a part of a record, or several records
     * @return the clear octets, possibly none
     * @throws SSLException if a record is wrong, the handshake fails or the peer ended the session
     */
    public S7Data receive(S7Data octets) throws SSLException {
        S7Data all = rest.length() == 0 ? octets : new Writer().octets(rest).octets(octets).data();
        Writer w = new Writer();
        int at = 0;
        while (all.length() - at >= RECORD_HEADER) {
            int length = RECORD_HEADER + (int) all.unsigned(at + 3, 2);
            if (length > LONGEST_RECORD) {
                throw new SSLException("record longer than TLS allows");
            }
            if (all.length() - at < length) {
                break;
            }
            unwrap(ByteBuffer.wrap(all.slice(at, length).bytes()), w);
            at += length;
        }
        rest = all.slice(at, all.length() - at);
        return w.data();
    }

    private void unwrap(ByteBuffer record, Writer w) throws SSLException {
        boolean again = true;
        while (again) {
            clear.clear();
            SSLEngineResult r = engine.unwrap(record, clear);
            switch (r.getStatus()) {
                case BUFFER_OVERFLOW -> clear = ByteBuffer.allocate(engine.getSession().getApplicationBufferSize());
                case BUFFER_UNDERFLOW -> throw new SSLException("wrong record");
                case CLOSED -> throw new SSLException("the peer ended the TLS session");
                default -> {
                    clear.flip();
                    byte[] b = new byte[clear.remaining()];
                    clear.get(b);
                    w.octets(S7Data.of(b));
                    advance();
                    again = record.hasRemaining() || r.getHandshakeStatus() == HandshakeStatus.NEED_UNWRAP_AGAIN;
                }
            }
        }
    }

    /** Does what the handshake needs until it waits for the peer. */
    private void advance() throws SSLException {
        Writer w = new Writer();
        try {
            while (true) {
                HandshakeStatus s = engine.getHandshakeStatus();
                if (s == HandshakeStatus.NEED_TASK) {
                    Runnable task;
                    while ((task = engine.getDelegatedTask()) != null) {
                        task.run();
                    }
                } else if (s == HandshakeStatus.NEED_WRAP) {
                    wrap(ByteBuffer.allocate(0), w);
                } else {
                    break;
                }
            }
        } finally {
            if (w.size() > 0) {
                records.accept(w.data()); // Also an alert, when the handshake fails.
            }
        }
        if (!done && engine.getHandshakeStatus() == HandshakeStatus.NOT_HANDSHAKING
                && engine.getSession().getProtocol().startsWith("TLS")) {
            done = true;
            established.run();
        }
    }

    /** {@return {@code true} after the handshake} */
    public boolean isEstablished() {
        return done;
    }

    /** {@return the TLS session} */
    public SSLSession session() {
        return engine.getSession();
    }

    private static Method exporter() throws ReflectiveOperationException {
        return Class.forName("javax.net.ssl.ExtendedSSLSession").getMethod("exportKeyingMaterialData", String.class,
                byte[].class, int.class);
    }

    /**
     * Tells if {@link #export} works. It depends on the Java that runs the program, not on the one that compiled it.
     *
     * @return {@code true} from Java 25 on
     */
    public static boolean canExport() {
        try {
            return exporter().getParameterCount() > 0;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    /**
     * Derives a secret from the session (RFC 5705, RFC 8446).
     *
     * @param label  the label
     * @param length the number of octets
     * @return the secret, or {@code null} when this Java version has no such function: it came with Java 25
     */
    public S7Data export(String label, int length) {
        try {
            return S7Data.of((byte[]) exporter().invoke(engine.getSession(), label, null, length));
        } catch (ReflectiveOperationException e) {
            return null; // This Java or this session cannot export.
        }
    }
}
