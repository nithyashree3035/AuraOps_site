package com.auraops.AuraOps.ai;

public final class AiFixExceptions {
    private AiFixExceptions() {}

    public static class AiDisabledException extends RuntimeException {
        public AiDisabledException(String msg) { super(msg); }
    }

    public static class AiLowConfidenceException extends RuntimeException {
        public AiLowConfidenceException(String msg) { super(msg); }
    }

    public static class AiBlockedPatchException extends RuntimeException {
        public AiBlockedPatchException(String msg) { super(msg); }
    }
}