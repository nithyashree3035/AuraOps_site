package com.auraops.AuraOps.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class ErrorExtractor {

    // Anchors that usually signal a meaningful error section
    private static final String[] ANCHORS = new String[]{
            "Some problems were encountered while processing the POMs",
            "dependencies.dependency.version",
            "BUILD FAILURE",
            "Failed to execute goal",
            "COMPILATION ERROR",
            "cannot find symbol",
            "There are test failures",
            "Tests run:",
            "Caused by:"
    };

    public List<ErrorBlock> extractAll(String logs) {

        String[] lines = logs.split("\n");
        int n = lines.length;

        Set<String> uniqueSnippets = new LinkedHashSet<>();
        List<ErrorBlock> blocks = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            String line = lines[i];

            String matched = matchAnchor(line);
            if (matched == null) continue;

            int start = Math.max(0, i - 80);
            int end = Math.min(n, i + 120);

            String snippet = slice(lines, start, end);

            // de-dup by content
            if (uniqueSnippets.add(snippet)) {
                ErrorType t = classify(line, snippet);
                blocks.add(new ErrorBlock(t, line.trim(), snippet));
            }
        }

        // fallback if nothing found
        if (blocks.isEmpty()) {
            String snippet = slice(lines, Math.max(0, n - 250), n);
            blocks.add(new ErrorBlock(ErrorType.UNKNOWN, "NO_ANCHOR_FOUND", snippet));
        }

        return blocks;
    }

    private String matchAnchor(String line) {
        for (String a : ANCHORS) {
            if (line.contains(a)) return a;
        }
        return null;
    }

    private ErrorType classify(String anchorLine, String snippet) {
        String s = (anchorLine + "\n" + snippet).toLowerCase();

        if (s.contains("pom") || s.contains("processing the poms") || s.contains("dependencies.dependency.version")) {
            return ErrorType.POM_ERROR;
        }
        if (s.contains("compilation error") || s.contains("cannot find symbol")) {
            return ErrorType.COMPILATION_ERROR;
        }
        if (s.contains("there are test failures") || s.contains("tests run:")) {
            return ErrorType.TEST_FAILURE;
        }
        return ErrorType.UNKNOWN;
    }

    private String slice(String[] lines, int start, int end) {
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < end; i++) {
            sb.append(lines[i]).append("\n");
        }
        return sb.toString();
    }
}