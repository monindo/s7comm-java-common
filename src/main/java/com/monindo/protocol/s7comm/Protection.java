package com.monindo.protocol.s7comm;

/**
 * The protection of a CPU, as the CPU gives it. Level 1 is full access, level 2 is read only, and level 3 is no access
 * without the password. The value 0 means that the CPU does not give the field.
 *
 * @param selectorLevel      the level that the mode selector sets
 * @param parameterizedLevel the level that the CPU settings set
 * @param validLevel         the level that applies now
 * @param modeSelector       the position of the mode selector: 1 RUN, 2 RUN-P, 3 STOP, 4 MRES
 * @param startupSwitch      the position of the start-up switch: 1 cold restart, 2 warm restart
 */
public record Protection(int selectorLevel, int parameterizedLevel, int validLevel, int modeSelector,
        int startupSwitch) {
}
