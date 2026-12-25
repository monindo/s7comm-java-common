package com.monindo.protocol.s7comm.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.monindo.protocol.s7comm.CpuIdentity;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.diagnostics.DiagnosticEvent;
import com.monindo.protocol.s7comm.kb.MiniJson;
import com.monindo.protocol.s7comm.support.MessageRedaction.Layer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class AnomalyReportsTest {

    private static final DiagnosticEvent.Type MALFORMED = DiagnosticEvent.Type.SECURITY_MALFORMED;
    private static final String READ_ANSWER = "3203000000010002000900000401 ff040028 1122334455";
    private final List<String> lines = new ArrayList<>();
    private final AtomicLong now = new AtomicLong();
    private final AnomalyReports reports = new AnomalyReports("client", AnomalyReportsTest.class, Runnable::run,
            lines::add, now::get);

    private static S7Data hex(String text) {
        return S7Data.ofHex(text.replace(" ", ""));
    }

    private static String redacted(String message, Layer layer) {
        return MessageRedaction.redact(hex(message), layer).octets().hex();
    }

    private Map<String, Object> json(int line) {
        String l = lines.get(line);
        return MiniJson.object(MiniJson.parse(l.substring(l.indexOf("{\"schema\""))));
    }

    @Test
    void valuesNamesAndPasswordsAreRemoved() {
        String[][] cases = {
            // Read answer: two items, an odd length with its fill octet.
            {"3203000000010002000c00000402 ff040008 1100 ff040008 2200", "3203000000010002000c00000402 ff040008 0000 ff040008 0000"},
            // Read job: only addresses.
            {"320100000001000e00000401120a10020001000184000000", "320100000001000e00000401120a10020001000184000000"},
            // Write job.
            {"320100000001000e00060501120a10020002000184000000 00040010 abcd",
                "320100000001000e00060501120a10020002000184000000 00040010 0000"},
            // Write answer: codes.
            {"32030000000100020001000005 01 0a", "32030000000100020001000005 01 0a"},
            // Status list: the identifier, the index and the counts stay.
            {"320700000001000c000e 000112081284010100000000 ff09000a 0011000100020001 4142",
                "320700000001000c000e 000112081284010100000000 ff09000a 0011000100020001 0000"},
            // Password.
            {"3207000000010008000c 0001120411450100 ff090008 6464616264646162",
                "3207000000010008000c 0001120411450100 ff090008 0000000000000000"},
            // Upload: the block.
            {"3203000000010002000600001e00 000200fb 7070", "3203000000010002000600001e00 000000000000"},
            // Unknown function.
            {"3201000000010003000077 0102", "3201000000010003000077 0000"},
            // Another protocol.
            {"720101", "720100"}, {"32", "32"}, {"", ""}};
        for (String[] c : cases) {
            assertThat(redacted(c[0], Layer.S7)).as(c[0]).isEqualTo(c[1].replace(" ", ""));
        }
        assertThat(redacted("02f080" + READ_ANSWER, Layer.COTP))
                .isEqualTo("02f0803203000000010002000900000401ff0400280000000000");
        assertThat(redacted("02f080 41424344", Layer.COTP)).isEqualTo("02f08041420000");
        assertThat(redacted("11e00000000100c00109c1020100c2020102", Layer.COTP))
                .isEqualTo("11e00000000100c00109c1020100c2020102");
    }

    @Test
    void redactionNeverThrows() {
        Random random = new Random(5);
        for (int i = 0; i < 20_000; i++) {
            byte[] b = new byte[random.nextInt(60)];
            random.nextBytes(b);
            if (b.length > 11) {
                b[0] = 0x32;
                b[1] = (byte) (random.nextBoolean() ? 7 : 1 + random.nextInt(3));
                b[6] = 0;
                b[7] = (byte) random.nextInt(20);
            }
            S7Data message = S7Data.of(b);
            assertThatCode(() -> {
                assertThat(MessageRedaction.redact(message, Layer.S7).octets().length()).isEqualTo(message.length());
                reports.report(MALFORMED, Layer.S7, message, "x");
            }).as(message.hex()).doesNotThrowAnyException();
        }
        assertThat(lines).hasSizeLessThanOrEqualTo(AnomalyReports.LINES_PER_MINUTE);
    }

    @Test
    void aReportHasWhatAnIssueNeeds() {
        reports.identity(new CpuIdentity("6ES7 416", "5.2.0", "", "secret station", "", "", ""));
        String detail = reports.report(MALFORMED, Layer.S7, hex(READ_ANSWER), "the answer has another length");
        assertThat(detail).matches("the answer has another length \\(report [0-9a-f]{8}\\)");
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0)).startsWith("S7comm anomaly report ").contains("/s7comm-java-client/issues/new?")
                .doesNotContain("secret", "1122334455").matches("[ -~]+");
        Map<String, Object> r = json(0);
        assertThat(r).containsEntry("schema", "s7comm-anomaly/1").containsEntry("security", false)
                .containsEntry("role", "client");
        assertThat(detail).contains((String) r.get("id"));
        assertThat((String) r.get("signature")).startsWith("service/SECURITY_MALFORMED/read/");
        assertThat(MiniJson.object(r.get("cpu"))).containsEntry("orderNumber", "6ES7 416");
        assertThat(MiniJson.object(r.get("frame"))).containsEntry("layer", "s7");
    }

    @Test
    void theNumberOfLinesIsBounded() {
        String first = reports.report(MALFORMED, Layer.S7, hex(READ_ANSWER), "length 5");
        assertThat(reports.report(MALFORMED, Layer.S7, hex(READ_ANSWER), "length 6")).endsWith(first.substring(8));
        assertThat(lines).hasSize(1);
        now.addAndGet(AnomalyReports.REPEAT_NANOS);
        reports.report(MALFORMED, Layer.S7, hex(READ_ANSWER), "length 7");
        assertThat(((Number) json(1).get("occurrences")).intValue()).isEqualTo(2);
        for (int i = 0; i < 50; i++) {
            reports.report(MALFORMED, Layer.S7, hex(READ_ANSWER), "other " + "x".repeat(i));
        }
        assertThat(lines).hasSize(1 + AnomalyReports.LINES_PER_MINUTE);
        assertThat(reports.report(MALFORMED, Layer.S7, hex(READ_ANSWER), "too long; see ClientLimits answerOctets"))
                .isEqualTo("too long; see ClientLimits answerOctets");
    }

    @Test
    void anUnexpectedExceptionAsksForAPrivateReport() {
        RuntimeException e = new IllegalStateException("with data");
        reports.unexpected(Layer.COTP, hex("02f080"), e);
        assertThat(lines.get(0)).contains("privately", "/security/policy").doesNotContain("with data", "issues/new");
        assertThat(json(0)).containsEntry("security", true);
        e.setStackTrace(new StackTraceElement[] {new StackTraceElement("org.example.App", "f", "App.java", 1)});
        reports.unexpected(Layer.COTP, hex("02f080"), e);
        assertThat(lines).hasSize(1);
    }

    @Test
    void stagesAndAFullExecutor() {
        assertThat(AnomalyReports.stage(MALFORMED, Layer.S7, hex("3201"))).isEqualTo("header");
        assertThat(AnomalyReports.stage(MALFORMED, Layer.COTP, hex("01"))).isEqualTo("cotp");
        assertThat(AnomalyReports.stage(DiagnosticEvent.Type.SECURITY_UNMATCHED, Layer.S7, hex(READ_ANSWER)))
                .isEqualTo("transaction");
        String[][] services = {{"32010000000000010000f0", "setup"}, {"3201000000000001000005", "write"},
            {"320100000000000100001d", "function-1d"}, {"32010000000000000000", "-"}, {"3207000000000001000000", "userdata"},
            {"320700000000000800000001120411420500", "userdata-42-05"}, {"33", "-"}};
        for (String[] s : services) {
            assertThat(AnomalyReports.service(Layer.S7, hex(s[0]))).isEqualTo(s[1]);
        }
        assertThat(AnomalyReports.service(Layer.COTP, hex("02"))).isEqualTo("-");
        AnomalyReports full = new AnomalyReports("server", AnomalyReportsTest.class, r -> {
            throw new RejectedExecutionException();
        }, lines::add, now::get);
        assertThat(full.report(MALFORMED, Layer.S7, hex(READ_ANSWER), "x")).isEqualTo("x");
        AnomalyReports.systemLogger();
    }
}
