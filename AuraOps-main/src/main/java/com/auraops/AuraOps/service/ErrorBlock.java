package com.auraops.AuraOps.service;

public record ErrorBlock(
        ErrorType type,
        String snippet,
        String anchorLine
) {
    public ErrorBlock(ErrorType type, String snippet) {
        this(type, snippet, "");
    }
}