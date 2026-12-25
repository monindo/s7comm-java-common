package com.monindo.protocol.s7comm.plus;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.s7comm.kb.Kb;
import com.monindo.protocol.s7comm.kb.MiniJson;
import com.monindo.protocol.s7comm.kb.Requirement;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The checksums against the values that CPUs sent. */
class SymbolChecksumTest {

    private static final Map<String, Object> VECTORS = Kb.object("regression/symbol-checksum.json");

    private static List<Map<String, Object>> cases(String name) {
        List<Map<String, Object>> l = Kb.array(VECTORS, name).stream().map(MiniJson::object).toList();
        assertThat(l).isNotEmpty();
        return l;
    }

    private static long number(Map<String, Object> c, String key) {
        return Long.parseLong(((String) c.get(key)).substring(2), 16);
    }

    private static List<TypeMember.Dimension> dimensions(Map<String, Object> c) {
        List<TypeMember.Dimension> l = new ArrayList<>();
        for (Object o : Kb.array(c, "bounds")) {
            List<?> b = (List<?>) o;
            int low = ((Number) b.get(0)).intValue();
            l.add(0, new TypeMember.Dimension(low, ((Number) b.get(1)).longValue() - low + 1));
        }
        return l;
    }

    @Test
    void knownCheckValue() {
        assertThat(SymbolChecksum.of("123456789".getBytes(StandardCharsets.US_ASCII))).isEqualTo(0x6C9F84A8L);
    }

    @Test
    @Requirement("REQ-PLUS-032")
    void membersAsCpusSendThem() {
        for (Map<String, Object> c : cases("members")) {
            assertThat(SymbolChecksum.member((String) c.get("name"), ((Number) c.get("data_type")).intValue(), dimensions(c)))
                    .as("%s", c).isEqualTo(number(c, "checksum"));
        }
    }

    @Test
    @Requirement("REQ-PLUS-033")
    void itemOfARequest() {
        for (Map<String, Object> c : cases("items")) {
            assertThat(SymbolChecksum.item(number(c, "member_checksum"))).as("%s", c).isEqualTo(number(c, "checksum"));
        }
        assertThat(SymbolChecksum.item(0)).isZero();
    }
}
