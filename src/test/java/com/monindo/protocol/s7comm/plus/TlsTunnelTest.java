package com.monindo.protocol.s7comm.plus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.kb.Requirement;
import com.monindo.protocol.s7comm.transport.TlsTunnel;
import com.monindo.protocol.s7comm.wire.PlusWire;
import java.time.Duration;
import java.util.ArrayDeque;
import javax.net.ssl.SSLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Two ends of TLS that give each other their records. */
class TlsTunnelTest {

    private final ArrayDeque<S7Data> toServer = new ArrayDeque<>();
    private final ArrayDeque<S7Data> toClient = new ArrayDeque<>();
    private int established;

    private TlsTunnel[] pair(String protocol, int piece) throws SSLException {
        var a = PlusWire.engine(true);
        a.setEnabledProtocols(new String[] {protocol});
        TlsTunnel client = new TlsTunnel(() -> a, toServer::add, () -> established++);
        TlsTunnel server = new TlsTunnel(() -> PlusWire.engine(false), toClient::add, () -> established++);
        server.start();
        client.start();
        while (!toServer.isEmpty() || !toClient.isEmpty()) {
            if (!toServer.isEmpty()) {
                give(server, toServer.poll(), piece);
            }
            if (!toClient.isEmpty()) {
                give(client, toClient.poll(), piece);
            }
        }
        return new TlsTunnel[] {client, server};
    }

    private static S7Data give(TlsTunnel to, S7Data octets, int piece) throws SSLException {
        var w = new com.monindo.protocol.s7comm.codec.Writer();
        for (int at = 0; at < octets.length(); at += piece) {
            w.octets(to.receive(octets.slice(at, Math.min(piece, octets.length() - at))));
        }
        return w.data();
    }

    @ParameterizedTest
    @ValueSource(strings = {"TLSv1.3", "TLSv1.2"})
    void dataGoesBothWaysInAnyPieces(String protocol) throws Exception {
        TlsTunnel[] t = pair(protocol, 100);
        assertThat(established).isEqualTo(2);
        assertThat(t[0].isEstablished() && t[1].isEstablished()).isTrue();
        assertThat(t[0].session().getProtocol()).isEqualTo(protocol);
        S7Data large = S7Data.of(new byte[40_000]);
        t[0].send(large);
        assertThat(give(t[1], toServer.poll(), 7_000)).isEqualTo(large);
        t[1].send(S7Data.ofHex("0102"));
        assertThat(give(t[0], toClient.poll(), 1)).isEqualTo(S7Data.ofHex("0102"));
    }

    @Test
    void theSecretIsThereFromJava25On() throws Exception {
        TlsTunnel[] t = pair("TLSv1.3", 10_000);
        S7Data mine = t[0].export(Legitimation.LABEL, Legitimation.SECRET);
        if (Runtime.version().feature() < 25) {
            assertThat(mine).isNull();
        } else {
            assertThat(mine.length()).isEqualTo(32);
            assertThat(t[1].export(Legitimation.LABEL, Legitimation.SECRET)).isEqualTo(mine);
        }
    }

    @Test
    @Requirement({"SEC-RES-003"})
    void nothingIsSentBeforeTheSessionIsThere() throws Exception {
        TlsTunnel early = new TlsTunnel(() -> PlusWire.engine(true), toServer::add, () -> established++);
        early.start();
        // Without the refusal the caller would never come back.
        assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> assertThatThrownBy(() -> early.send(S7Data.ofHex("0102"))).isInstanceOf(SSLException.class));
        assertThat(established).isZero();
    }

    @Test
    @Requirement({"REQ-PLUS-003"})
    void wrongRecordsAreRefused() throws Exception {
        TlsTunnel[] t = pair("TLSv1.3", 10_000);
        assertThatThrownBy(() -> t[0].receive(S7Data.ofHex("170303ffff"))).isInstanceOf(SSLException.class);
        t[1].send(S7Data.ofHex("0102"));
        byte[] b = toClient.poll().bytes();
        b[b.length - 1] ^= 1;
        assertThatThrownBy(() -> t[0].receive(S7Data.of(b))).isInstanceOf(SSLException.class);
    }
}
