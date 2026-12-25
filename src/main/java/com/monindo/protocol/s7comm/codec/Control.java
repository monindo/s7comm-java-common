package com.monindo.protocol.s7comm.codec;

import com.monindo.protocol.s7comm.MalformedMessageException;
import com.monindo.protocol.s7comm.S7Data;
import java.nio.charset.StandardCharsets;

/** The jobs that change the state of a CPU, and the password. */
public final class Control {

    private static final String PROGRAM = "P_PROGRAM";
    /** The characters of a password at most. */
    public static final int PASSWORD = 8;

    private Control() {
    }

    /** What a job asks a CPU to do. */
    public enum Action {
        /** Stop the program. */
        STOP,
        /** Start the program and keep the retentive data. */
        WARM_RESTART,
        /** Start the program with the initial data. */
        COLD_RESTART,
        /** Another service. */
        OTHER
    }

    /** {@return the job that stops the CPU} */
    public static Pdu stop() {
        return Pdu.job(new Writer().u8(Pdu.STOP).zeros(5).u8(PROGRAM.length()).text(PROGRAM).data(), S7Data.empty());
    }

    /**
     * The job that starts the CPU.
     *
     * @param cold {@code true} for a cold restart
     * @return the job
     */
    public static Pdu start(boolean cold) {
        String argument = cold ? "C " : "";
        return Pdu.job(new Writer().u8(Pdu.PROGRAM_INVOCATION).zeros(6).u8(0xFD).u16(argument.length()).text(argument)
                .u8(PROGRAM.length()).text(PROGRAM).data(), S7Data.empty());
    }

    /**
     * What a job asks for.
     *
     * @param job a job of function {@link Pdu#STOP} or {@link Pdu#PROGRAM_INVOCATION}
     * @return the action
     * @throws MalformedMessageException if the parameters do not fit
     */
    public static Action action(Pdu job) {
        Reader r = new Reader(job.parameters());
        if (r.u8() == Pdu.STOP) {
            return Action.STOP;
        }
        r.skip(7);
        String argument = text(r.octets(r.u16()));
        String name = text(r.octets(r.u8()));
        if (!PROGRAM.equals(name)) {
            return Action.OTHER;
        }
        return argument.isEmpty() ? Action.WARM_RESTART : "C ".equals(argument) ? Action.COLD_RESTART : Action.OTHER;
    }

    private static String text(S7Data d) {
        return new String(d.bytes(), StandardCharsets.ISO_8859_1);
    }

    /**
     * Encodes a password. The encoding is reversible: it does not protect the password.
     *
     * @param password 1 to 8 characters of ISO 8859-1
     * @return the 8 octets
     * @throws IllegalArgumentException if the password is too long, empty or has another character
     */
    public static S7Data password(char[] password) {
        if (password.length < 1 || password.length > PASSWORD) {
            throw new IllegalArgumentException("the password must have 1 to 8 characters");
        }
        Writer w = new Writer();
        int[] e = new int[PASSWORD];
        for (int i = 0; i < PASSWORD; i++) {
            int c = i < password.length ? password[i] : ' ';
            if (c > 0xFF) {
                throw new IllegalArgumentException("the password has a character that is not in ISO 8859-1");
            }
            e[i] = c ^ 0x55 ^ (i < 2 ? 0 : e[i - 2]);
            w.u8(e[i]);
        }
        return w.data();
    }
}
