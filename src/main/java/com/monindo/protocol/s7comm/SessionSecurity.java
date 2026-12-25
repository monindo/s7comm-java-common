package com.monindo.protocol.s7comm;

/** What protects an S7comm-plus session on the network, from the strongest to the weakest. */
public enum SessionSecurity {

    /** TLS: nobody on the network can read or change the messages, and the certificate proves who the CPU is. */
    TLS,

    /**
     * A session key, the protection of CPUs without TLS. Each message has a code that shows a change, but everybody on the
     * network can read the values. All CPUs of a family share one private key, and it is no longer secret: an attacker who has
     * it can take the place of the CPU.
     */
    SESSION_KEY,

    /** Nothing. Everybody on the network can read and change the messages. */
    NONE;

    /**
     * Compares two protections.
     *
     * @param least the weakest one that is good enough
     * @return {@code true} if this one is as strong as {@code least}, or stronger
     */
    public boolean satisfies(SessionSecurity least) {
        return compareTo(least) <= 0;
    }
}
