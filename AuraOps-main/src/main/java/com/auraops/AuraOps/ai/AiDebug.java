package com.auraops.AuraOps.ai;

public final class AiDebug {

    private AiDebug() {}

    public static void log(long runId, String msg) {
        System.out.println("[AI][runId=" + runId + "] " + msg);
    }

    public static String mask(String s) {
        if (s == null || s.isBlank()) return "(empty)";
        int keep = Math.min(6, s.length());
        return s.substring(0, keep) + "..." + "(len=" + s.length() + ")";
    }

    public static String safePreview(String s, int max) {
        if (s == null) return "(null)";
        String t = s.replace("\r", "").replace("\n", "\\n");
        if (t.length() <= max) return t;
        return t.substring(0, max) + "...(truncated,len=" + t.length() + ")";
    }
}