package com.monindo.protocol.s7comm.support;

import com.monindo.protocol.s7comm.CpuIdentity;
import com.monindo.protocol.s7comm.S7Data;
import com.monindo.protocol.s7comm.codec.Pdu;
import com.monindo.protocol.s7comm.diagnostics.DiagnosticEvent;
import java.lang.module.ModuleDescriptor;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

/**
 * Anomaly reports: a message that the library refuses as malformed, or an answer that matches no job, becomes one line
 * on the {@link System.Logger} {@value #LOGGER}. The line asks the user to open an issue, and holds a JSON report with
 * the redacted message. The library sends nothing anywhere: the user decides.
 *
 * <p>Bounds: one line for each signature, then one an hour with the count; at most {@value #MAX_SIGNATURES} signatures;
 * at most {@value #LINES_PER_MINUTE} lines a minute. The message is redacted on the calling thread.
 */
public final class AnomalyReports {

    /** The logger of the reports. */
    public static final String LOGGER = "com.monindo.protocol.s7comm.anomaly";
    /** The format of a report. */
    public static final String SCHEMA = "s7comm-anomaly/1";

    static final int MAX_SIGNATURES = 256;
    static final int LINES_PER_MINUTE = 10;
    static final long REPEAT_NANOS = TimeUnit.HOURS.toNanos(1);
    private static final long MINUTE_NANOS = TimeUnit.MINUTES.toNanos(1);
    private static final String TRACKER = "https://github.com/monindo/s7comm-java-";
    private static final String LIBRARY = "com.monindo.protocol.s7comm.";
    private static final int MAX_STACK = 16;
    private static final int MAX_TEXT = 64;
    private static final int MAX_DETAIL = 160;
    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z.+-]{1,40}");
    /** A detail that names a setting tells of a bound of the application, not of an anomaly. */
    private static final String SETTING = "; see ";

    private static final class Seen {
        String id;
        long loggedAt;
        long occurrences;
    }

    private final String role;
    private final String version;
    private final Executor executor;
    private final Consumer<String> sink;
    private final LongSupplier clock;
    private final Map<String, Seen> seen = new LinkedHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private volatile CpuIdentity identity;
    private long windowStart;
    private int inWindow;

    /**
     * The reports of one client or one server.
     *
     * @param role     {@code client} or {@code server}
     * @param library  a class of that library, to find its version
     * @param executor where the lines are written
     * @param sink     receives each line; {@link #systemLogger()} in production
     * @param clock    nanoseconds, {@code System::nanoTime} in production
     */
    public AnomalyReports(String role, Class<?> library, Executor executor, Consumer<String> sink, LongSupplier clock) {
        this.role = Objects.requireNonNull(role, "role");
        this.version = version(library);
        this.executor = Objects.requireNonNull(executor, "executor");
        this.sink = Objects.requireNonNull(sink, "sink");
        this.clock = clock;
        this.windowStart = clock.getAsLong();
    }

    /** {@return a sink that logs each line as a warning on {@value #LOGGER}} */
    public static Consumer<String> systemLogger() {
        System.Logger log = System.getLogger(LOGGER);
        return line -> log.log(System.Logger.Level.WARNING, line);
    }

    /**
     * Keeps the order number and the firmware of the CPU for the next reports.
     *
     * @param cpu the identity that the CPU gave
     */
    public void identity(CpuIdentity cpu) {
        this.identity = cpu;
    }

    /**
     * Reports a message.
     *
     * @param type    the type of the diagnostic event about it
     * @param layer   where the message starts
     * @param message the message as received
     * @param detail  the detail of the event
     * @return the detail, and {@code (report <id>)} when there is a line about this anomaly
     */
    public String report(DiagnosticEvent.Type type, MessageRedaction.Layer layer, S7Data message, String detail) {
        return String.valueOf(detail).contains(SETTING) ? detail : report(type, layer, message, detail, List.of());
    }

    /**
     * Reports an exception that must not happen. The line asks for a private report. An exception of code outside the
     * library gives no line.
     *
     * @param layer   where the message starts
     * @param message the message that the library handled
     * @param failure the exception
     */
    public void unexpected(MessageRedaction.Layer layer, S7Data message, RuntimeException failure) {
        List<String> stack = new ArrayList<>();
        boolean ours = false;
        for (StackTraceElement f : failure.getStackTrace()) {
            boolean library = f.getClassName().startsWith(LIBRARY);
            if (stack.isEmpty() && !library && !f.getClassName().startsWith("java.")
                    && !f.getClassName().startsWith("jdk.")) {
                break; // It started in other code.
            }
            ours |= library;
            if (library && stack.size() < MAX_STACK) {
                stack.add(f.getClassName() + "." + f.getMethodName() + ":" + f.getLineNumber());
            }
        }
        if (ours) {
            report(DiagnosticEvent.Type.HANDLER_ERROR, layer, message, "unexpected "
                    + failure.getClass().getSimpleName(), stack);
        }
    }

    private String report(DiagnosticEvent.Type type, MessageRedaction.Layer layer, S7Data message, String detail,
            List<String> stack) {
        String stage = stage(type, layer, message);
        String service = service(layer, message);
        String signature = stage + "/" + type + "/" + service + "/" + sha256((type + "|" + stage + "|" + service + "|"
                + DIGITS.matcher(detail).replaceAll("#")).getBytes(StandardCharsets.UTF_8)).substring(0, 4);
        long occurrences;
        String id;
        synchronized (seen) {
            long now = clock.getAsLong();
            Seen s = seen.get(signature);
            if (s == null && seen.size() >= MAX_SIGNATURES) {
                return detail;
            }
            if (s != null) {
                s.occurrences++;
            }
            if (s != null && now - s.loggedAt < REPEAT_NANOS || !budget(now)) {
                return s == null ? detail : withId(detail, s.id);
            }
            if (s == null) {
                s = new Seen();
                s.occurrences = 1;
                seen.put(signature, s);
            }
            s.id = String.format("%08x", random.nextInt());
            s.loggedAt = now;
            id = s.id;
            occurrences = s.occurrences;
            s.occurrences = 0;
        }
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", type.name());
        event.put("stage", stage);
        event.put("service", service);
        event.put("message", Diagnostics.sanitize(detail));
        if (!stack.isEmpty()) {
            event.put("stack", stack);
        }
        Map<String, Object> report = new LinkedHashMap<>();
        report.put("schema", SCHEMA);
        report.put("id", id);
        report.put("signature", signature);
        report.put("security", !stack.isEmpty());
        report.put("time", Instant.now().truncatedTo(ChronoUnit.SECONDS).toString());
        report.put("library", "s7comm-" + role + " " + version);
        report.put("java", Runtime.version().toString());
        report.put("role", role);
        report.put("event", event);
        CpuIdentity cpu = identity;
        if (cpu != null) {
            report.put("cpu", Map.of("orderNumber", text(cpu.orderNumber()), "firmware", text(cpu.firmware())));
        }
        report.put("frame", frame(layer, message));
        report.put("occurrences", occurrences);
        try {
            executor.execute(() -> sink.accept(line(id, type, signature, !stack.isEmpty(), report)));
        } catch (RejectedExecutionException e) {
            return detail;
        }
        return withId(detail, id);
    }

    private static Map<String, Object> frame(MessageRedaction.Layer layer, S7Data message) {
        MessageRedaction.Redacted r = MessageRedaction.redact(message, layer);
        Map<String, Object> frame = new LinkedHashMap<>();
        frame.put("layer", layer == MessageRedaction.Layer.S7 ? "s7" : "cotp");
        frame.put("hex", r.octets().hex());
        frame.put("redacted", r.zeros().stream().map(z -> List.of(z.offset(), z.length())).toList());
        return frame;
    }

    private static String withId(String detail, String id) {
        String suffix = " (report " + id + ")";
        String d = Diagnostics.sanitize(detail);
        return d.substring(0, Math.min(d.length(), MAX_DETAIL - suffix.length())) + suffix;
    }

    /** Called with the lock. */
    private boolean budget(long now) {
        if (now - windowStart >= MINUTE_NANOS) {
            windowStart = now;
            inWindow = 0;
        }
        return ++inWindow <= LINES_PER_MINUTE;
    }

    /** Where the decoding stopped. */
    static String stage(DiagnosticEvent.Type type, MessageRedaction.Layer layer, S7Data message) {
        if (layer == MessageRedaction.Layer.COTP) {
            return "cotp";
        }
        try {
            Pdu.decode(message);
            return type == DiagnosticEvent.Type.SECURITY_UNMATCHED ? "transaction" : "service";
        } catch (RuntimeException e) {
            return "header";
        }
    }

    /** The service of a message, from its codes only. */
    static String service(MessageRedaction.Layer layer, S7Data message) {
        if (layer == MessageRedaction.Layer.COTP) {
            return message.length() < 2 ? "-" : String.format("tpdu-%02x", message.unsigned(1, 1));
        }
        try {
            Pdu pdu = Pdu.decode(message);
            if (pdu.type() == Pdu.USER_DATA) {
                return pdu.parameters().length() < 7 ? "userdata"
                        : String.format("userdata-%02x-%02x", pdu.parameters().unsigned(5, 1),
                                pdu.parameters().unsigned(6, 1));
            }
            return switch (pdu.function()) {
                case Pdu.READ -> "read";
                case Pdu.WRITE -> "write";
                case Pdu.SETUP -> "setup";
                case -1 -> "-";
                default -> String.format("function-%02x", pdu.function());
            };
        } catch (RuntimeException e) {
            return "-";
        }
    }

    private String line(String id, DiagnosticEvent.Type type, String signature, boolean security,
            Map<String, Object> report) {
        String start = "S7comm anomaly report " + id + " (" + type + ")";
        String json = json(report);
        if (security) {
            return start + ": possible security issue in the library. Do not open a public issue: send this whole line "
                    + "privately, as " + TRACKER + role + "/security/policy says. " + json;
        }
        return start + ". Please report it: open " + TRACKER + role + "/issues/new?template=protocol-anomaly.yml&title="
                + URLEncoder.encode("Protocol anomaly " + signature, StandardCharsets.UTF_8)
                + " and paste this whole line (addresses of hosts, values and names are removed). " + json;
    }

    private static String text(String fromPeer) {
        return fromPeer.substring(0, Math.min(fromPeer.length(), MAX_TEXT));
    }

    private static String json(Object value) {
        return switch (value) {
            case Map<?, ?> m -> "{" + String.join(",", m.entrySet().stream()
                    .map(e -> json(e.getKey()) + ":" + json(e.getValue())).toList()) + "}";
            case List<?> l -> "[" + String.join(",", l.stream().map(AnomalyReports::json).toList()) + "]";
            case String s -> string(s);
            default -> value.toString(); // Numbers and booleans.
        };
    }

    private static String string(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c < 0x20 || c > 0x7E) {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
        return sb.append('"').toString();
    }

    private static String version(Class<?> c) {
        ModuleDescriptor d = c.getModule().getDescriptor();
        String v = d == null ? null : d.rawVersion().orElse(null);
        return v != null && VERSION.matcher(v).matches() ? v : "unknown";
    }

    private static String sha256(byte[] octets) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(octets));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing", e);
        }
    }
}
