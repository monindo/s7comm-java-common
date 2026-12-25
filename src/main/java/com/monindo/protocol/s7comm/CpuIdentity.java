package com.monindo.protocol.s7comm;

import java.util.Objects;

/**
 * What a CPU tells about itself. A field is empty when the CPU does not give it. The text comes from the device: escape
 * it before you put it in a log or on a terminal.
 *
 * @param orderNumber  the order number, for example {@code 6ES7 315-2EH14-0AB0}
 * @param firmware     the firmware version, for example {@code 3.2.6}
 * @param stationName  the name of the station
 * @param moduleName   the name of the CPU in the project
 * @param moduleType   the type name, for example {@code CPU 315-2 PN/DP}
 * @param serialNumber the serial number
 * @param copyright    the copyright text
 */
public record CpuIdentity(String orderNumber, String firmware, String stationName, String moduleName,
        String moduleType, String serialNumber, String copyright) {

    /**
     * Checks the fields.
     *
     * @throws NullPointerException if a field is {@code null}
     */
    public CpuIdentity {
        Objects.requireNonNull(orderNumber, "orderNumber");
        Objects.requireNonNull(firmware, "firmware");
        Objects.requireNonNull(stationName, "stationName");
        Objects.requireNonNull(moduleName, "moduleName");
        Objects.requireNonNull(moduleType, "moduleType");
        Objects.requireNonNull(serialNumber, "serialNumber");
        Objects.requireNonNull(copyright, "copyright");
    }
}
