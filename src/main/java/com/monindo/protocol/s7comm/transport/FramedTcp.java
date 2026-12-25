package com.monindo.protocol.s7comm.transport;

import com.monindo.protocol.s7comm.S7Data;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * TPKT packets over one TCP connection. The length field alone delimits them. Loop thread only.
 */
public final class FramedTcp implements EventLoop.Handler {

    /** The close reason when a packet is longer than {@link Bounds#maxPacket()}. */
    public static final String TOO_LONG = "packet longer than the limit";
    /** The close reason when a packet does not arrive whole within {@link Bounds#partialTimeout()}. */
    public static final String NOT_COMPLETED = "packet not completed in time";

    /** The close reason when a header is not a TPKT header: the next packet cannot be found. */
    public static final String NOT_TPKT = "not a TPKT packet";

    private static final int INITIAL_BUFFER = 512;
    private static final int HEADER = 4;
    private static final int VERSION = 3;
    private static final int SHORTEST = 7;

    /** Receives the packets of one connection. */
    public interface Listener {
        /** The connection is established (client side). */
        default void connected() {
        }

        /**
         * One complete packet arrived.
         *
         * @param packet its content, without the TPKT header
         */
        void packet(S7Data packet);

        /**
         * Called once.
         *
         * @param reason why the connection closed, for diagnostics
         */
        void closed(String reason);
    }

    /**
     * Bounds of one connection.
     *
     * @param maxPacket      longest accepted packet, header included
     * @param maxPendingSend largest number of octets that wait to be sent
     * @param partialTimeout time to finish a started packet
     */
    public record Bounds(int maxPacket, int maxPendingSend, Duration partialTimeout) {
    }

    private final EventLoop loop;
    private final SocketChannel channel;
    private final Bounds bounds;
    private final ArrayDeque<ByteBuffer> pending = new ArrayDeque<>();
    private SelectionKey key;
    private Listener listener;
    private ByteBuffer in = ByteBuffer.allocate(INITIAL_BUFFER);
    private EventLoop.Timer partialTimer;
    private int pendingOctets;
    private long lastReceived = System.nanoTime();
    private boolean closed;

    private FramedTcp(EventLoop loop, SocketChannel channel, Bounds bounds) {
        this.loop = loop;
        this.channel = channel;
        this.bounds = bounds;
    }

    /**
     * Takes a connected channel.
     *
     * @param loop     the loop that owns the channel
     * @param channel  the channel, connected
     * @param bounds   the bounds of the connection
     * @param listener the receiver of the packets
     * @return the connection, registered for reading
     * @throws IOException if the channel cannot be configured or registered
     */
    public static FramedTcp accepted(EventLoop loop, SocketChannel channel, Bounds bounds, Listener listener)
            throws IOException {
        FramedTcp t = new FramedTcp(loop, channel, bounds);
        t.listener = listener;
        t.configure();
        t.key = loop.register(channel, SelectionKey.OP_READ, t);
        return t;
    }

    /**
     * Starts a non-blocking connect. {@link Listener#connected()} or {@link Listener#closed} follows.
     *
     * @param loop     the loop that owns the channel
     * @param remote   the address of the peer
     * @param bounds   the bounds of the connection
     * @param listener the receiver of the packets
     * @return the connection
     * @throws IOException if the channel cannot be opened, configured or registered, or the connect fails at once
     */
    public static FramedTcp connect(EventLoop loop, InetSocketAddress remote, Bounds bounds, Listener listener)
            throws IOException {
        SocketChannel channel = SocketChannel.open();
        FramedTcp t = new FramedTcp(loop, channel, bounds);
        t.listener = listener;
        boolean ok = false;
        try {
            t.configure();
            boolean now = channel.connect(remote);
            t.key = loop.register(channel, now ? SelectionKey.OP_READ : SelectionKey.OP_CONNECT, t);
            if (now) {
                loop.execute(() -> {
                    if (!t.closed) {
                        t.listener.connected();
                    }
                });
            }
            ok = true;
        } finally {
            if (!ok) {
                channel.close();
            }
        }
        return t;
    }

    private void configure() throws IOException {
        channel.configureBlocking(false);
        channel.setOption(StandardSocketOptions.TCP_NODELAY, true);
    }

    /** {@return the {@link System#nanoTime()} of the last octets received, or of the creation} */
    public long lastReceivedNanos() {
        return lastReceived;
    }

    /** {@return {@code true} after {@link #close(String)}} */
    public boolean isClosed() {
        return closed;
    }

    /**
     * Sends a packet, or queues it while the socket is full. The connection closes when the queue would hold more than
     * {@link Bounds#maxPendingSend()} octets, or a write fails. Does nothing on a closed connection.
     *
     * @param content the content, without the TPKT header
     */
    public void send(S7Data content) {
        if (closed) {
            return;
        }
        int total = HEADER + content.length();
        byte[] octets = ByteBuffer.allocate(total).put((byte) VERSION).put((byte) 0).putShort((short) total)
                .put(content.bytes()).array();
        if (pendingOctets + octets.length > bounds.maxPendingSend()) {
            close("send queue full");
            return;
        }
        pendingOctets += octets.length;
        pending.add(ByteBuffer.wrap(octets));
        try {
            flush();
        } catch (IOException e) {
            close("write failed: " + e.getMessage());
        }
    }

    private void flush() throws IOException {
        if (!channel.isConnected()) {
            return;
        }
        ByteBuffer b;
        while ((b = pending.peek()) != null) {
            pendingOctets -= channel.write(b);
            if (b.hasRemaining()) {
                key.interestOps(SelectionKey.OP_READ | SelectionKey.OP_WRITE);
                return;
            }
            pending.poll();
        }
        key.interestOps(SelectionKey.OP_READ);
    }

    @Override
    public void ready(SelectionKey ready) throws IOException {
        if (ready.isConnectable() && channel.finishConnect()) {
            ready.interestOps(SelectionKey.OP_READ);
            flush();
            listener.connected();
            return;
        }
        if (ready.isValid() && ready.isWritable()) {
            flush();
        }
        if (ready.isValid() && ready.isReadable()) {
            read();
        }
    }

    private void read() throws IOException {
        int n = channel.read(in);
        if (n < 0) {
            close("closed by peer");
            return;
        }
        if (n > 0) {
            lastReceived = System.nanoTime();
            deliver();
        }
    }

    private void deliver() {
        in.flip();
        while (!closed && in.remaining() >= HEADER) {
            int total = in.getShort(in.position() + 2) & 0xFFFF;
            if (in.get(in.position()) != VERSION || total < SHORTEST) {
                close(NOT_TPKT);
                return;
            }
            if (total > bounds.maxPacket()) {
                close(TOO_LONG);
                return;
            }
            if (in.remaining() < total) {
                break;
            }
            byte[] content = new byte[total - HEADER];
            in.position(in.position() + HEADER);
            in.get(content);
            stopPartialTimer();
            listener.packet(S7Data.of(content));
        }
        if (closed) {
            return;
        }
        compact();
    }

    /** Keeps the started packet and sizes the buffer for it. */
    private void compact() {
        int left = in.remaining();
        int needed = left >= HEADER ? in.getShort(in.position() + 2) & 0xFFFF : 0;
        int size = Math.max(INITIAL_BUFFER, Math.max(needed, left));
        if (size > in.capacity() || (in.capacity() > INITIAL_BUFFER && size == INITIAL_BUFFER)) {
            byte[] rest = Arrays.copyOfRange(in.array(), in.position(), in.limit());
            in = ByteBuffer.allocate(size).put(rest);
        } else {
            in.compact();
        }
        if (left == 0) {
            stopPartialTimer();
        } else if (partialTimer == null) {
            partialTimer = loop.schedule(bounds.partialTimeout(), () -> close(NOT_COMPLETED));
        }
    }

    private void stopPartialTimer() {
        if (partialTimer != null) {
            partialTimer.cancel();
            partialTimer = null;
        }
    }

    @Override
    public void abort(String reason) {
        close(reason);
    }

    /**
     * Closes the connection, drops the queued packets and calls {@link Listener#closed(String)}. A second call does
     * nothing.
     *
     * @param reason why the connection closes, for diagnostics
     */
    public void close(String reason) {
        if (closed) {
            return;
        }
        closed = true;
        stopPartialTimer();
        pending.clear();
        try {
            channel.close();
        } catch (IOException e) {
            // Closing: nothing to do with the error.
            pendingOctets = 0;
        }
        listener.closed(reason);
    }
}
