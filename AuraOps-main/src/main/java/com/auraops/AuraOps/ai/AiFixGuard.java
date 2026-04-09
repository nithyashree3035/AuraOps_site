package com.auraops.AuraOps.ai;

import com.auraops.AuraOps.service.FixPlan;
import com.auraops.AuraOps.service.Patch;

import java.util.ArrayList;
import java.util.List;

public class AiFixGuard {

    private final List<String> allowPathPrefixes;
    private final int maxPatches;

    // Old code compatibility: no-arg
    public AiFixGuard() {
        this(List.of("src/", "pom.xml"), 6);
    }

    // Old code compatibility: single int
    public AiFixGuard(int maxPatches) {
        this(List.of("src/", "pom.xml"), maxPatches);
    }

    // ✅ Compatibility with your GitHubActionsService usage
    public AiFixGuard(List<String> allowPathPrefixes, int maxPatches) {
        this.allowPathPrefixes = (allowPathPrefixes == null || allowPathPrefixes.isEmpty())
                ? List.of("src/", "pom.xml")
                : List.copyOf(allowPathPrefixes);
        this.maxPatches = Math.max(1, maxPatches);
    }

    public FixPlan sanitize(FixPlan plan) {
        if (plan == null) return null;

        List<Patch> safe = new ArrayList<>();
        if (plan.patches() != null) {
            for (Patch p : plan.patches()) {
                if (p == null) continue;

                String path = safeStr(p.path());
                if (path.isBlank()) continue;

                String lower = path.toLowerCase();

                // block dangerous
                if (lower.contains("target/") || lower.contains("node_modules/") || lower.contains(".git/")) continue;
                if (lower.endsWith(".class") || lower.endsWith(".jar") || lower.endsWith(".zip")) continue;

                // allowlist prefixes
                if (!isAllowed(path)) continue;

                safe.add(p);
                if (safe.size() >= maxPatches) break;
            }
        }

        return new FixPlan(
                plan.owner(),
                plan.repo(),
                plan.runId(),
                plan.baseBranch(),
                plan.newBranch(),
                plan.prTitle(),
                plan.prBody(),
                List.copyOf(safe),
                plan.confidence()
        );
    }

    private boolean isAllowed(String path) {

    // Always allow root pom.xml
    if ("pom.xml".equalsIgnoreCase(path)) {
        return true;
    }

    for (String prefix : allowPathPrefixes) {
        if (path.startsWith(prefix)) {
            return true;
        }
    }

    return false;
}

    private String safeStr(String s) {
        return s == null ? "" : s.trim();
    }
}