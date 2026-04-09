package com.auraops.AuraOps.ai;

import com.auraops.AuraOps.service.FixPlan;
import com.auraops.AuraOps.service.Patch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AiFixMergePlanner {

    /**
     * Merge rule-based plan + AI plan:
     * - combine patches (dedupe by path + commitMessage)
     * - prefer AI PR title/body if present
     * - confidence = max(ruleBased, ai)
     */
    public FixPlan merge(FixPlan rb, FixPlan aiPlan) {

        // Dedupe patches while preserving order
        Map<String, Patch> merged = new LinkedHashMap<>();

        if (rb != null && rb.patches() != null) {
            for (Patch p : rb.patches()) {
                merged.put(key(p), p);
            }
        }

        if (aiPlan != null && aiPlan.patches() != null) {
            for (Patch p : aiPlan.patches()) {
                merged.putIfAbsent(key(p), p);
            }
        }

        List<Patch> mergedPatches = new ArrayList<>(merged.values());

        String owner = pick(aiPlan != null ? aiPlan.owner() : null, rb != null ? rb.owner() : null);
        String repo = pick(aiPlan != null ? aiPlan.repo() : null, rb != null ? rb.repo() : null);
        long runId = (aiPlan != null && aiPlan.runId() != 0) ? aiPlan.runId() : (rb != null ? rb.runId() : 0);

        String baseBranch = pick(aiPlan != null ? aiPlan.baseBranch() : null, rb != null ? rb.baseBranch() : null, "main");
        String newBranch = pick(aiPlan != null ? aiPlan.newBranch() : null, rb != null ? rb.newBranch() : null, "auraops-ai-merge-" + runId);

        String prTitle = pick(aiPlan != null ? aiPlan.prTitle() : null, rb != null ? rb.prTitle() : null, "Auto-fix");
        String prBody = pick(aiPlan != null ? aiPlan.prBody() : null, rb != null ? rb.prBody() : null, "");

        double confRb = rb != null ? rb.confidence() : 0.0;
        double confAi = aiPlan != null ? aiPlan.confidence() : 0.0;
        double confidence = Math.max(confRb, confAi);

        return FixPlan.builder(owner, repo, runId)
                .baseBranch(baseBranch)
                .newBranch(newBranch)
                .prTitle(prTitle)
                .prBody(prBody)
                .addPatches(mergedPatches)
                .confidence(confidence)
                .build();
    }

    private String key(Patch p) {
        return (p == null ? "null" : (p.path() + "||" + p.commitMessage()));
    }

    private String pick(String a, String b) {
        if (a != null && !a.isBlank()) return a;
        if (b != null && !b.isBlank()) return b;
        return "";
    }

    private String pick(String a, String b, String fallback) {
        String x = pick(a, b);
        return (x == null || x.isBlank()) ? fallback : x;
    }
}