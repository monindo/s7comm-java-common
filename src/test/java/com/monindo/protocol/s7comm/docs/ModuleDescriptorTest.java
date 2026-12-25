package com.monindo.protocol.s7comm.docs;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
/** The JPMS boundary of s7comm-common: the API is exported to all, the internal packages to client and server only, nothing is opened. */
class ModuleDescriptorTest {

    @Test
    void onlyTheApiIsExported() throws IOException {
        var d = ModuleChecks.descriptor("com.monindo.protocol.s7comm.common");
        Set<String> roles = Set.of("com.monindo.protocol.s7comm.client", "com.monindo.protocol.s7comm.server");
        assertThat(ModuleChecks.exports(d)).isEqualTo(Map.of(
                "com.monindo.protocol.s7comm", Set.of(),
                "com.monindo.protocol.s7comm.diagnostics", Set.of(),
                "com.monindo.protocol.s7comm.codec", roles,
                "com.monindo.protocol.s7comm.plus", roles,
                "com.monindo.protocol.s7comm.registry", roles,
                "com.monindo.protocol.s7comm.support", roles,
                "com.monindo.protocol.s7comm.transport", roles));
        ModuleChecks.closedAndPackagesComplete(d, Set.of("java.base"));
    }
}
