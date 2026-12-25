package com.monindo.protocol.s7comm.plus;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Writer;
import java.util.ArrayList;
import java.util.List;

/** Frames of S7comm-plus. A stream of octets holds them, one after the other. */
public final class PlusFrames {

    /** The first octet of a frame. */
    public static final int PROTOCOL = 0x72;
    /** Version of the frames before and during the creation of a session. */
    public static final int V1 = 1;
    /** Version of the frames of a session over TLS. */
    public static final int V2 = 2;
    /** Version of the frames of a session with a session key. */
    public static final int V3 = 3;
    /** Version of a system event. */
    public static final int EVENT = 0xFE;
    private static final int HEADER = 4;
    /** The most octets of a message in one frame that these libraries send. */
    public static final int FRAME_DATA = 900;
    private static final int SHORTEST_EVENT = 16;

    /**
     * A whole message.
     *
     * @param version the version of its frames
     * @param frames  the data of each frame
     */
    public record Message(int version, List<S7Data> frames) {

        /** Copies the list. */
        public Message {
            frames = List.copyOf(frames);
        }

        /** {@return the joined data, with the tags of version 3} */
        public S7Data data() {
            if (frames.size() == 1) {
                return frames.get(0);
            }
            Writer w = new Writer();
            frames.forEach(w::octets);
            return w.data();
        }

        /**
         * The content.
         *
         * @param key the session key, or {@code null} in a session without one
         * @return the joined data, without tags
         * @throws MalformedMessageException if a tag is wrong or missing, or the session has no key for the tags
         */
        public S7Data open(S7Data key) {
            if (key == null != (version != V3)) {
                throw new MalformedMessageException("unexpected version of a frame");
            }
            return key == null ? data() : FrameTags.open(key, frames);
        }
    }

    private PlusFrames() {
    }

    /**
     * Writes a message as frames.
     *
     * @param version the version
     * @param data    the data
     * @return the octets, with the last frame
     */
    public static S7Data encode(int version, S7Data data) {
        Writer w = new Writer();
        int from = 0;
        do {
            int n = Math.min(FRAME_DATA, data.length() - from);
            w.u8(PROTOCOL).u8(version).u16(n).octets(data.slice(from, n));
            from += n;
        } while (from < data.length());
        return w.u8(PROTOCOL).u8(version).u16(0).data();
    }

    /** Joins the frames of a stream, up to a bound. Used by one thread. */
    public static final class Joiner {

        private final int maxOctets;
        private final int maxFrame;
        private S7Data rest = S7Data.empty();
        private List<S7Data> parts;
        private int size;
        private int version;

        /**
         * A joiner.
         *
         * @param maxOctets the longest message
         */
        public Joiner(int maxOctets) {
            this.maxOctets = maxOctets;
            this.maxFrame = Math.min(maxOctets, 0xFFFF);
        }

        /**
         * Adds octets of the stream.
         *
         * @param octets the octets
         * @return the messages that are complete now
         * @throws MalformedMessageException if the octets are not frames, or a message is too long
         */
        public List<Message> add(S7Data octets) {
            S7Data all = rest.length() == 0 ? octets : new Writer().octets(rest).octets(octets).data();
            List<Message> out = new ArrayList<>();
            int at = 0;
            while (all.length() - at >= HEADER) {
                int length = (int) all.unsigned(at + 2, 2);
                if (all.unsigned(at, 1) != PROTOCOL || length > maxFrame) {
                    throw new MalformedMessageException("not a frame of S7comm-plus, or a frame that is too long");
                }
                if (all.length() - at - HEADER < length) {
                    break;
                }
                frame((int) all.unsigned(at + 1, 1), all.slice(at + HEADER, length), out);
                at += HEADER + length;
            }
            rest = all.slice(at, all.length() - at);
            return out;
        }

        /** {@return {@code true} when no message has started} */
        boolean idle() {
            return parts == null && rest.length() == 0;
        }

        private void frame(int frameVersion, S7Data data, List<Message> out) {
            if (frameVersion == EVENT && data.length() == 0) {
                return;
            }
            if (frameVersion == EVENT) {
                if (data.length() < SHORTEST_EVENT) {
                    throw new MalformedMessageException("system event cut short");
                }
                out.add(new Message(EVENT, List.of(data)));
                return;
            }
            if (frameVersion < V1 || frameVersion > V3 || parts != null && version != frameVersion) {
                throw new MalformedMessageException("unexpected version of a frame");
            }
            if (data.length() == 0) {
                if (parts != null) {
                    out.add(new Message(version, parts));
                    parts = null;
                }
                return;
            }
            if (parts == null) {
                parts = new ArrayList<>();
                size = 0;
                version = frameVersion;
            }
            size += data.length() + HEADER;
            if (size > maxOctets) {
                throw new MalformedMessageException("message longer than the limit");
            }
            parts.add(data);
        }
    }
}
