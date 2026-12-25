package com.monindo.protocol.s7comm;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class DeviceProfileTest {

    private static DeviceProfile[] with(S7Type type) {
        return Stream.of(DeviceProfile.values()).filter(p -> p.has(type)).toArray(DeviceProfile[]::new);
    }

    @Test
    void theFactsOfTheFamilies() {
        assertThat(DeviceProfile.S7_300.slot()).hasValue(2);
        assertThat(DeviceProfile.S7_1200.slot()).hasValue(1);
        assertThat(DeviceProfile.S7_1500.slot()).hasValue(1);
        assertThat(Stream.of(DeviceProfile.values()).filter(p -> p.slot().isEmpty())).containsExactly(
                DeviceProfile.S7_400, DeviceProfile.S7_200, DeviceProfile.LOGO);
        assertThat(with(S7Type.LREAL)).containsExactly(DeviceProfile.S7_1200, DeviceProfile.S7_1500);
        assertThat(with(S7Type.LINT)).containsExactly(DeviceProfile.S7_1500);
        assertThat(with(S7Type.REAL)).containsExactly(DeviceProfile.values());
    }
}
