package com.ggrgg.createredstonelinkgui.unit;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Enforces the two AGENTS.md handler rules that no runtime tier can catch: every client-to-server
 * payload handler runs inside {@code context.enqueueWork(...)} (Hard invariant 5) and calls a
 * {@code PayloadGuards} method (Conventions). Both are one omitted line away from being violated:
 * such a payload compiles, passes every other test, and is a security or threading bug.
 *
 * <p>This reads <em>source text</em>, not bytecode, on purpose. It is a convention check, so the
 * failure has to name the file the author must edit, not a line in a class file. It also cannot be
 * a bytecode check in practice: {@code enqueueWork} is a lambda call that leaves no marker.
 *
 * <p>Unknown payloads with a {@code handleServer} fail; payloads without one must be listed in
 * {@link #NO_SERVER_HANDLER} with a reason. That direction matters — an unlisted file is the
 * signal, so renaming {@code handleServer} cannot silently make this test vacuous.
 *
 * <p>Falsified by deleting the {@code PayloadGuards} line from one handler (TST-05): the test
 * then names that file.
 */
class PayloadHandlerConventionTest {

    /**
     * Set by {@code build.gradle}. NeoForge's {@code junit} run type does not promise a working
     * directory inside the project, so the absolute source root is handed over explicitly rather
     * than guessed from {@code user.dir}.
     */
    private static final String MAIN_SOURCES_PROPERTY = "createredstonelinkgui.mainSources";

    private static final Path NETWORK_PACKAGE =
        Path.of("com", "ggrgg", "createredstonelinkgui", "common", "network");

    /**
     * Payloads that legitimately have no {@code handleServer}, and why. Keep this exhaustive:
     * anything not listed and not guarded fails the test.
     */
    private static final Map<String, String> NO_SERVER_HANDLER = Map.of(
        "PresetSyncPayload",
        "server-to-client only: it pushes the authoritative preset attachment to its owner and"
            + " defines handleClient, so there is nothing server-side to guard"
    );

    @Test
    void everyServerPayloadHandlerIsThreadedAndGuarded() throws IOException {
        Map<String, String> payloads = payloadSources();
        assertTrue(payloads.size() >= 12,
            "expected at least 12 payload sources under " + NETWORK_PACKAGE + ", found "
                + payloads.size() + " - the scan root is wrong or files were moved");

        List<String> problems = new ArrayList<>();
        int guarded = 0;

        for (Map.Entry<String, String> entry : payloads.entrySet()) {
            String name = entry.getKey();
            List<String> bodies = methodBodies(stripCommentsAndLiterals(entry.getValue()), "handleServer");

            if (bodies.isEmpty()) {
                if (!NO_SERVER_HANDLER.containsKey(name)) {
                    problems.add(name + ": has no handleServer and is not listed in NO_SERVER_HANDLER."
                        + " If it really is client-bound, add it there with the reason; otherwise the"
                        + " handler was renamed and this test no longer sees it.");
                }
                continue;
            }

            for (String body : bodies) {
                if (!body.contains("enqueueWork")) {
                    problems.add(name + ": handleServer does not call context.enqueueWork(...)"
                        + " (Hard invariant 5 - payload handling runs off-thread)");
                }
                if (!body.contains("PayloadGuards.")) {
                    problems.add(name + ": handleServer does not call a PayloadGuards method"
                        + " (every client-to-server handler needs a permission gate)");
                }
            }
            guarded++;
        }

        if (!problems.isEmpty()) {
            fail("payload handler conventions violated:\n  - " + String.join("\n  - ", problems));
        }
        assertTrue(guarded >= 11, "expected at least 11 guarded handlers, found " + guarded);
    }

    /**
     * The exemption table must not rot: every entry has to still be a payload source, and must
     * still be a file with no server handler. An exemption that is no longer needed is a hole.
     */
    @Test
    void exemptionsAreAccurate() throws IOException {
        Map<String, String> payloads = payloadSources();
        List<String> problems = new ArrayList<>();

        for (Map.Entry<String, String> exemption : NO_SERVER_HANDLER.entrySet()) {
            String name = exemption.getKey();
            String source = payloads.get(name);
            if (source == null) {
                problems.add(name + " is listed in NO_SERVER_HANDLER but no such payload source exists");
                continue;
            }
            if (!methodBodies(stripCommentsAndLiterals(source), "handleServer").isEmpty()) {
                problems.add(name + " is listed as having no server handler but declares handleServer;"
                    + " it must be guarded and removed from the exemption table");
            }
            if (exemption.getValue().isBlank()) {
                problems.add(name + " has a blank exemption reason");
            }
        }

        if (!problems.isEmpty()) {
            fail("payload handler exemptions are stale:\n  - " + String.join("\n  - ", problems));
        }
    }

    // ------------------------------------------------------------------ source scanning

    private static Map<String, String> payloadSources() throws IOException {
        Path networkDir = mainSources().resolve(NETWORK_PACKAGE);
        assertTrue(Files.isDirectory(networkDir),
            "payload source directory not found: " + networkDir + " (see " + MAIN_SOURCES_PROPERTY + ")");

        Map<String, String> byClassName = new LinkedHashMap<>();
        try (Stream<Path> files = Files.list(networkDir)) {
            for (Path file : files.sorted().toList()) {
                String fileName = file.getFileName().toString();
                if (!fileName.endsWith("Payload.java")) {
                    continue;
                }
                byClassName.put(fileName.substring(0, fileName.length() - ".java".length()),
                    Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        return byClassName;
    }

    private static Path mainSources() {
        String configured = System.getProperty(MAIN_SOURCES_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        // Fallback for an IDE run that did not inherit the Gradle property.
        return Path.of("src", "main", "java");
    }

    /**
     * Returns the body of every {@code name(...) { ... }} declaration, brace-matched. Comments and
     * literals are removed first by the caller, so text appearing in a Javadoc cannot satisfy an
     * assertion.
     */
    private static List<String> methodBodies(String source, String name) {
        List<String> bodies = new ArrayList<>();
        int from = 0;
        while (true) {
            int at = source.indexOf(name, from);
            if (at < 0) {
                return bodies;
            }
            from = at + name.length();

            int afterName = from;
            while (afterName < source.length() && Character.isWhitespace(source.charAt(afterName))) {
                afterName++;
            }
            if (afterName >= source.length() || source.charAt(afterName) != '(') {
                continue; // a reference such as Foo::handleServer, not a declaration
            }

            int open = source.indexOf('{', afterName);
            if (open < 0) {
                return bodies;
            }
            int depth = 0;
            int i = open;
            for (; i < source.length(); i++) {
                char c = source.charAt(i);
                if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                    if (depth == 0) {
                        break;
                    }
                }
            }
            bodies.add(source.substring(open, Math.min(i + 1, source.length())));
        }
    }

    /** Blanks out comments and string/char literals while preserving line structure. */
    static String stripCommentsAndLiterals(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        int n = source.length();
        while (i < n) {
            char c = source.charAt(i);
            if (c == '/' && i + 1 < n && source.charAt(i + 1) == '/') {
                while (i < n && source.charAt(i) != '\n') {
                    out.append(' ');
                    i++;
                }
            } else if (c == '/' && i + 1 < n && source.charAt(i + 1) == '*') {
                out.append("  ");
                i += 2;
                while (i + 1 < n && !(source.charAt(i) == '*' && source.charAt(i + 1) == '/')) {
                    out.append(source.charAt(i) == '\n' ? '\n' : ' ');
                    i++;
                }
                if (i + 1 < n) {
                    out.append("  ");
                    i += 2;
                }
            } else if (c == '"') {
                out.append('"');
                i++;
                while (i < n) {
                    char d = source.charAt(i);
                    if (d == '\\') {
                        out.append("  ");
                        i += 2;
                        continue;
                    }
                    out.append(d == '\n' ? '\n' : ' ');
                    i++;
                    if (d == '"') {
                        break;
                    }
                }
            } else if (c == '\'') {
                out.append('\'');
                i++;
                while (i < n) {
                    char d = source.charAt(i);
                    if (d == '\\') {
                        out.append("  ");
                        i += 2;
                        continue;
                    }
                    out.append(' ');
                    i++;
                    if (d == '\'') {
                        break;
                    }
                }
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
