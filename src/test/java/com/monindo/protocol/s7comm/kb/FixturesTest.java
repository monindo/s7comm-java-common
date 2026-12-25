package com.monindo.protocol.s7comm.kb;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The test data loads without the knowledge base. The private part is checked only in a private tree. */
class FixturesTest {

    @Test
    void publicFixturesLoadFromTheClassPath() {
        for (String registry : List.of("areas", "error-codes", "return-codes", "transport-sizes")) {
            assertThat(Kb.array(Kb.object("registries/" + registry + ".json"), "entries")).as(registry).isNotEmpty();
        }
        assertThat(Kb.array(Kb.object("regression/frame-vectors.json"), "vectors")).hasSizeGreaterThan(200);
        assertThat(Kb.array(Kb.object("regression/fuzz-cases.json"), "cases")).hasSizeGreaterThan(20);
    }

    @Test
    void privateFixturesArePresentInAPrivateTree() {
        assertThat(Kb.privateFixture("recorded-vectors.json")).isRegularFile();
    }
}
