package com.monindo.protocol.s7comm.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.s7comm.diagnostics.DiagnosticEvent;
import com.monindo.protocol.s7comm.registry.CodeNames;
import java.util.ArrayList;
import java.util.List;
import com.monindo.protocol.s7comm.kb.Kb;
import com.monindo.protocol.s7comm.kb.MiniJson;
import com.monindo.protocol.s7comm.kb.Requirement;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SEC-ERR-001")
class SupportTest {

    @Test
    @Requirement("SEC-ERR-001")
    void diagnosticsAreBoundedEscapedAndIsolated() {
        List<Runnable> queue = new ArrayList<>();
        List<DiagnosticEvent> seen = new ArrayList<>();
        Diagnostics d = new Diagnostics(seen::add, queue::add);
        for (int i = 0; i < Diagnostics.PENDING_LIMIT + 10; i++) {
            d.emit(DiagnosticEvent.Type.FAILURE, "peer", "line\nforged\u001b" + "x".repeat(500));
        }
        assertThat(queue).hasSize(Diagnostics.PENDING_LIMIT);
        queue.forEach(Runnable::run);
        assertThat(seen.get(0).detail()).startsWith("line\\u000aforged\\u001b").hasSizeLessThan(200);
        assertThat(d.statistics().count(DiagnosticEvent.Type.FAILURE)).isEqualTo(Diagnostics.PENDING_LIMIT + 10);
        Diagnostics throwing = new Diagnostics(e -> {
            throw new IllegalStateException();
        }, Runnable::run);
        throwing.emit(DiagnosticEvent.Type.REQUEST, "", "");
        assertThat(throwing.statistics().count(DiagnosticEvent.Type.HANDLER_ERROR)).isOne();
    }

    @Test
    @Requirement("REQ-RC-004")
    void anUnknownCodeKeepsItsNumber() {
        assertThat(CodeNames.returnCode(5)).isEqualTo("invalid address");
        assertThat(CodeNames.returnCode(0x42)).isEqualTo("code 66");
        assertThat(CodeNames.error(0xD209)).isEqualTo("block not found");
        assertThat(CodeNames.disconnect(3)).isEqualTo("address unknown");
        assertThat(CodeNames.language(4)).isEqualTo("SCL");
    }

    @Test
    void theNamesAreThoseOfTheRegistries() {
        java.util.Map<String, java.util.function.IntFunction<String>> names = java.util.Map.of("return-codes",
                CodeNames::returnCode, "error-codes", CodeNames::error, "disconnect-reasons", CodeNames::disconnect,
                "block-languages", CodeNames::language);
        names.forEach((registry, name) -> {
            for (Object o : Kb.array(Kb.object("registries/" + registry + ".json"), "entries")) {
                var e = MiniJson.object(o);
                assertThat(name.apply(((Number) e.get("value")).intValue())).isEqualTo(e.get("name"));
            }
        });
    }

    @Test
    void anExecutorThatRefusesLosesTheEventOnly() {
        Diagnostics d = new Diagnostics(e -> {
        }, r -> {
            throw new java.util.concurrent.RejectedExecutionException();
        });
        d.emit(DiagnosticEvent.Type.FAILURE, "p", "x");
        assertThat(d.statistics().count(DiagnosticEvent.Type.FAILURE)).isOne();
    }
}
