package com.monindo.protocol.s7comm.transport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.diagnostics.DiagnosticEvent;
import com.monindo.protocol.s7comm.support.Diagnostics;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import com.monindo.protocol.s7comm.kb.Requirement;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Framing and bounds against a plain socket on the loopback. */
@Tag("SEC-RES-001")
class TransportTest {

    private static final class Sink implements FramedTcp.Listener {
        final LinkedBlockingQueue<S7Data> packets = new LinkedBlockingQueue<>();
        final CompletableFuture<Void> connected = new CompletableFuture<>();
        final CompletableFuture<String> closed = new CompletableFuture<>();

        @Override
        public void connected() {
            connected.complete(null);
        }

        @Override
        public void packet(S7Data packet) {
            packets.add(packet);
        }

        @Override
        public void closed(String reason) {
            closed.complete(reason);
        }
    }

    private static final FramedTcp.Bounds BOUNDS = new FramedTcp.Bounds(2_000, 5_000, Duration.ofMillis(200));

    private static EventLoop loop() {
        return EventLoop.start("test", new Diagnostics(e -> {
        }, Runnable::run));
    }

    private static FramedTcp connect(EventLoop loop, int port, Sink sink) {
        CompletableFuture<FramedTcp> f = new CompletableFuture<>();
        loop.execute(() -> {
            try {
                f.complete(FramedTcp.connect(loop,
                        new InetSocketAddress(InetAddress.getLoopbackAddress(), port), BOUNDS, sink));
            } catch (IOException e) {
                f.completeExceptionally(e);
            }
        });
        return f.join();
    }

    private static <T> T get(CompletableFuture<T> f) throws Exception {
        return f.get(5, TimeUnit.SECONDS);
    }

    /** A packet with its TPKT header. */
    private static byte[] tpkt(int content) {
        byte[] b = new byte[content + 4];
        b[0] = 3;
        b[2] = (byte) (b.length >> 8);
        b[3] = (byte) b.length;
        return b;
    }

    @Test
    @Requirement({"REQ-TPKT-001", "REQ-TPKT-003", "SEC-PKT-001"})
    void packetsAreDelimitedByTheLengthField() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                EventLoop loop = loop()) {
            Sink sink = new Sink();
            connect(loop, server.getLocalPort(), sink);
            try (Socket peer = server.accept()) {
                get(sink.connected);
                byte[] one = tpkt(1_500);
                byte[] two = tpkt(3);
                byte[] both = java.util.Arrays.copyOf(one, one.length + two.length);
                System.arraycopy(two, 0, both, one.length, two.length);
                for (int from = 0; from < both.length; from += 700) {
                    peer.getOutputStream().write(both, from, Math.min(700, both.length - from));
                    peer.getOutputStream().flush();
                }
                assertThat(sink.packets.poll(5, TimeUnit.SECONDS).length()).isEqualTo(1_500);
                assertThat(sink.packets.poll(5, TimeUnit.SECONDS).length()).isEqualTo(3);
                // A started packet that does not end closes the connection.
                peer.getOutputStream().write(one, 0, 40);
                assertThat(get(sink.closed)).isEqualTo("packet not completed in time");
            }
        }
    }

    @Test
    @Requirement({"REQ-TPKT-002", "SEC-PKT-001", "SEC-RES-001"})
    void wrongHeadersLongPacketsAndFullQueuesClose() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 2, InetAddress.getLoopbackAddress());
                EventLoop loop = loop()) {
            for (var wrong : java.util.Map.of("packet longer than the limit", tpkt(3_000), "not a TPKT packet",
                    new byte[] {4, 0, 0, 7, 2, 0, 0}).entrySet()) {
                Sink sink = new Sink();
                connect(loop, server.getLocalPort(), sink);
                try (Socket peer = server.accept()) {
                    peer.getOutputStream().write(wrong.getValue());
                    assertThat(get(sink.closed)).isEqualTo(wrong.getKey());
                }
            }
            Sink shortest = new Sink();
            connect(loop, server.getLocalPort(), shortest);
            try (Socket peer = server.accept()) {
                peer.getOutputStream().write(new byte[] {3, 0, 0, 6, 0, 0});
                assertThat(get(shortest.closed)).isEqualTo("not a TPKT packet");
            }
            Sink second = new Sink();
            FramedTcp tcp = connect(loop, server.getLocalPort(), second);
            try (Socket peer = server.accept()) {
                get(second.connected);
                loop.execute(() -> tcp.send(S7Data.of(new byte[6_000])));
                assertThat(get(second.closed)).isEqualTo("send queue full");
                assertThat(peer.getInputStream().read()).isEqualTo(-1);
            }
        }
    }

    @Test
    void acceptedChannelsResetsAndRefusedConnects() throws Exception {
        try (java.nio.channels.ServerSocketChannel server = java.nio.channels.ServerSocketChannel.open();
                EventLoop loop = loop()) {
            server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
            int port = ((InetSocketAddress) server.getLocalAddress()).getPort();
            Sink accepted = new Sink();
            Sink sink = new Sink();
            FramedTcp client = connect(loop, port, sink);
            java.nio.channels.SocketChannel channel = server.accept();
            CompletableFuture<FramedTcp> other = new CompletableFuture<>();
            loop.execute(() -> {
                try {
                    other.complete(FramedTcp.accepted(loop, channel, BOUNDS, accepted));
                } catch (IOException e) {
                    other.completeExceptionally(e);
                }
            });
            get(other);
            get(sink.connected);
            // Larger than a socket buffer, so that the write continues on the writable event.
            loop.execute(() -> {
                for (int i = 0; i < 2; i++) {
                    client.send(S7Data.of(new byte[1_900]));
                }
            });
            assertThat(accepted.packets.poll(5, TimeUnit.SECONDS)).isNotNull();
            assertThat(client.lastReceivedNanos()).isNotZero();
            assertThat(client.isClosed()).isFalse();
            loop.execute(() -> client.close("done"));
            assertThat(get(sink.closed)).isEqualTo("done");
            assertThat(get(accepted.closed)).isEqualTo("closed by peer");
            server.close();
            Sink refused = new Sink();
            connect(loop, port, refused);
            assertThat(get(refused.closed)).startsWith("I/O error");
        }
    }

    @Test
    @Requirement("SEC-LIFE-001")
    void timersAreIsolatedAndAClosedLoopRefusesTasks() throws Exception {
        EventLoop loop = loop();
        CompletableFuture<Void> timer = new CompletableFuture<>();
        loop.execute(() -> {
            loop.schedule(Duration.ofMillis(10), () -> {
                throw new IllegalStateException("isolated");
            });
            loop.schedule(Duration.ofMillis(20), () -> timer.complete(null));
        });
        get(timer);
        loop.close();
        assertThatThrownBy(() -> loop.execute(() -> {
        })).isInstanceOf(RejectedExecutionException.class);
    }

    @Test
    void aWatchdogRunsAfterSilenceOnly() throws Exception {
        try (EventLoop loop = loop()) {
            CompletableFuture<Long> expired = new CompletableFuture<>();
            CompletableFuture<Void> never = new CompletableFuture<>();
            long start = System.nanoTime();
            loop.execute(() -> {
                Watchdog w = Watchdog.start(loop, Duration.ofMillis(60), Duration.ofMillis(120),
                        () -> expired.complete(System.nanoTime() - start));
                loop.schedule(Duration.ofMillis(30), w::kick);
                Watchdog cancelled = Watchdog.start(loop, Duration.ofMillis(200), Duration.ofMillis(20),
                        () -> never.complete(null));
                cancelled.kick(); // The new deadline is before the planned one.
                cancelled.cancel();
            });
            assertThat(get(expired)).isGreaterThanOrEqualTo(150_000_000L);
            assertThat(never).isNotDone();
        }
    }

    @Test
    @Requirement("SEC-RES-003")
    void aFailingCloseHandlerDoesNotEndTheLoop() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                EventLoop loop = loop()) {
            CompletableFuture<Void> closed = new CompletableFuture<>();
            CompletableFuture<Void> connected = new CompletableFuture<>();
            loop.execute(() -> {
                try {
                    FramedTcp.connect(loop, new InetSocketAddress(InetAddress.getLoopbackAddress(),
                            server.getLocalPort()), BOUNDS, new FramedTcp.Listener() {
                                @Override
                                public void connected() {
                                    connected.complete(null);
                                }

                                @Override
                                public void packet(S7Data packet) {
                                    throw new IllegalStateException("a defect");
                                }

                                @Override
                                public void closed(String reason) {
                                    closed.complete(null);
                                    throw new IllegalStateException("another defect");
                                }
                            });
                } catch (IOException e) {
                    connected.completeExceptionally(e);
                }
            });
            try (Socket peer = server.accept()) {
                get(connected);
                peer.getOutputStream().write(tpkt(3));
                get(closed);
                Thread.sleep(100);
                CompletableFuture<Void> alive = new CompletableFuture<>();
                loop.execute(() -> alive.complete(null));
                get(alive);
            }
        }
    }

    @Test
    @Requirement("SEC-LIFE-001")
    void aLoopThatEndsOnAnErrorSaysSoAndClosesItsChannels() throws Exception {
        LinkedBlockingQueue<DiagnosticEvent> events = new LinkedBlockingQueue<>();
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            // The test expects the error: it prints nothing.
        });
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            EventLoop loop = EventLoop.start("test", new Diagnostics(events::add, Runnable::run));
            Sink sink = new Sink();
            connect(loop, server.getLocalPort(), sink);
            get(sink.connected);
            loop.execute(() -> {
                throw new StackOverflowError("test");
            });
            assertThat(get(sink.closed)).isEqualTo("closed");
            DiagnosticEvent event = events.poll(5, TimeUnit.SECONDS);
            assertThat(event).isNotNull();
            assertThat(event.type()).isEqualTo(DiagnosticEvent.Type.HANDLER_ERROR);
            assertThat(event.detail()).startsWith("the I/O thread ended: java.lang.StackOverflowError");
            assertThatThrownBy(() -> loop.execute(() -> {
            })).isInstanceOf(RejectedExecutionException.class);
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before);
        }
    }

    @Test
    @Requirement("SEC-LIFE-001")
    void everyAcceptedTaskRunsWhenTheLoopCloses() throws Exception {
        for (int round = 0; round < 1_000; round++) {
            EventLoop loop = loop();
            java.util.concurrent.atomic.AtomicInteger accepted = new java.util.concurrent.atomic.AtomicInteger();
            java.util.concurrent.atomic.AtomicInteger ran = new java.util.concurrent.atomic.AtomicInteger();
            Thread caller = Thread.ofPlatform().start(() -> {
                try {
                    while (true) {
                        loop.execute(ran::incrementAndGet);
                        accepted.incrementAndGet();
                    }
                } catch (RejectedExecutionException e) {
                    // The loop is closed.
                }
            });
            Thread.sleep(0, 200_000);
            loop.close();
            caller.join();
            assertThat(ran.get()).as("round %d", round).isEqualTo(accepted.get());
        }
    }

    @Test
    @Requirement("SEC-RES-001")
    void cancelledTimersDoNotAccumulate() throws Exception {
        try (EventLoop loop = loop()) {
            CompletableFuture<Integer> most = new CompletableFuture<>();
            CompletableFuture<Void> kept = new CompletableFuture<>();
            loop.execute(() -> {
                loop.schedule(Duration.ofMillis(50), () -> kept.complete(null));
                int n = 0;
                for (int i = 0; i < 10_000; i++) {
                    EventLoop.Timer t = loop.schedule(Duration.ofHours(1), () -> {
                    });
                    t.cancel();
                    t.cancel();
                    n = Math.max(n, loop.queuedTimers());
                }
                most.complete(n);
            });
            assertThat(get(most)).isLessThanOrEqualTo(EventLoop.CANCELLED_TIMERS + 2);
            get(kept);
        }
    }

    @Test
    @Requirement("SEC-LIFE-001")
    void aClosingLoopTakesNoNewChannel() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            EventLoop loop = loop();
            CompletableFuture<FramedTcp> f = new CompletableFuture<>();
            loop.execute(() -> {
                loop.close();
                try {
                    f.complete(FramedTcp.connect(loop, new InetSocketAddress(InetAddress.getLoopbackAddress(),
                            server.getLocalPort()), BOUNDS, new Sink()));
                } catch (IOException e) {
                    f.completeExceptionally(e);
                }
            });
            assertThatThrownBy(() -> get(f)).hasCauseInstanceOf(java.nio.channels.ClosedChannelException.class);
            loop.close();
        }
    }
}
