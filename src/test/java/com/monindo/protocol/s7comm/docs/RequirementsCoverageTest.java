package com.monindo.protocol.s7comm.docs;

import org.junit.jupiter.api.Test;

/** Traceability of s7comm-common (see {@link RequirementsCoverage}). */
class RequirementsCoverageTest {

    @Test
    void traceabilityIsConsistentAndTheMatrixIsCurrent() throws Exception {
        RequirementsCoverage.check();
    }
}
