package com.auraops.AuraOps.service;

import java.util.Objects;

public record Patch(
        String path,
        String commitMessage,
        PatchOp op
) {

    @FunctionalInterface
    public interface PatchOp {
        String apply(String original);
    }

    public String apply(String original) {
        return op.apply(original);
    }

    public static Patch replace(String path, String commitMessage, String from, String to) {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(commitMessage, "commitMessage");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");

        return new Patch(path, commitMessage, text -> {
            if (text == null) return null;
            return text.replace(from, to);
        });
    }
}