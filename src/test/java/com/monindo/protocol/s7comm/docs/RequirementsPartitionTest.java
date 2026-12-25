package com.monindo.protocol.s7comm.docs;

import static org.assertj.core.api.Assertions.assertThat;

import com.monindo.protocol.s7comm.kb.Kb;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
/** Every requirement of the knowledge base is listed by at least one of the three repositories. */
class RequirementsPartitionTest {

    @Test
    void everyRequirementHasAnOwner() throws IOException {
        Map<String, String> titles = RequirementsCoverage.kbTitles();
        Path siblings = Path.of(System.getProperty("s7comm.siblings.dir", "..")).toAbsolutePath().normalize();
        Set<String> listed = new TreeSet<>();
        for (String repo : List.of("s7comm-java-common", "s7comm-java-client", "s7comm-java-server")) {
            Path csv = repo.equals("s7comm-java-common")
                    ? Kb.basedir().resolve("internal/s7comm/requirement-status.csv")
                    : siblings.resolve(repo).resolve("internal/s7comm/requirement-status.csv");
            if (Boolean.getBoolean("s7comm.siblings.optional")) {
                Assumptions.assumeTrue(Files.isRegularFile(csv), "sibling not present: " + repo);
            }
            RequirementsCoverage.readStatusCsv(csv, titles).forEach(r -> listed.add(r.id()));
        }
        assertThat(listed).containsExactlyInAnyOrderElementsOf(titles.keySet());
    }
}
