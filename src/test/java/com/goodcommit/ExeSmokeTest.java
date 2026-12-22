package com.goodcommit;

import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Smoke test for the launch4j-wrapped executable: it must start and must not emit the
 * Java 21+ "restricted method" warning from JLine (which is silenced via
 * --enable-native-access=ALL-UNNAMED in the launch4j configuration).
 */
class ExeSmokeTest {

    @Test
    void exeStartsWithoutRestrictedMethodWarning() throws Exception {
        Path exe = Paths.get("target", "good-commit-cli.exe");
        if (!Files.isRegularFile(exe)) {
            // The .exe is only built by `mvn package`; skip when only compiling tests.
            return;
        }
        ProcessBuilder pb = new ProcessBuilder(exe.toAbsolutePath().toString(), "--version");
        pb.redirectErrorStream(true);
        Process process = pb.start();
        List<String> output = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                output.add(line);
            }
        }
        process.waitFor();
        String joined = String.join("\n", output);
        assertFalse(joined.contains("restricted method"),
                "The .exe emitted a 'restricted method' warning:\n" + joined);
    }
}