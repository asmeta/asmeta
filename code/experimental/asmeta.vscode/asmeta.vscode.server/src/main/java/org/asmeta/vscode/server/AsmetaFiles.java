package org.asmeta.vscode.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Reads model files the same way the ASMETA parser does: as UTF-8, replacing
 * invalid bytes with U+FFFD instead of failing.
 */
final class AsmetaFiles {

    private AsmetaFiles() {}

    static BufferedReader reader(Path file) throws IOException {
        // InputStreamReader replaces invalid input; it never throws MalformedInputException.
        return new BufferedReader(new InputStreamReader(Files.newInputStream(file), StandardCharsets.UTF_8));
    }

    static List<String> lines(Path file) throws IOException {
        try (BufferedReader reader = reader(file)) {
            return reader.lines().toList();
        }
    }
}
