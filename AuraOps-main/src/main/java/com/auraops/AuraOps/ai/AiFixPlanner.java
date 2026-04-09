package com.auraops.AuraOps.ai;

import com.auraops.AuraOps.service.ErrorBlock;
import com.auraops.AuraOps.service.FixPlan;

import java.util.List;

public class AiFixPlanner {

    private final OpenAiClient client;
    private final AiFixGuard guard;
    private final boolean enabled;
    private final double minConfidence;

    public AiFixPlanner(OpenAiClient client, AiFixGuard guard, boolean enabled, double minConfidence) {
        this.client = client;
        this.guard = guard;
        this.enabled = enabled;
        this.minConfidence = minConfidence;
    }

    public FixPlan plan(String owner, String repo, long runId, String baseBranch, List<ErrorBlock> blocks) {

        System.out.println("[AI][runId=" + runId + "] AiFixPlanner.plan() called");
        System.out.println("[AI][runId=" + runId + "] enabled=" + enabled + ", minConfidence=" + minConfidence);
        System.out.println("[AI][runId=" + runId + "] owner/repo=" + owner + "/" + repo + ", baseBranch=" + baseBranch);
        System.out.println("[AI][runId=" + runId + "] errorBlocks=" + (blocks == null ? 0 : blocks.size()));

        if (!enabled) {
            System.out.println("[AI][runId=" + runId + "] AI disabled");
            return FixPlan.empty(owner, repo, runId, baseBranch, "AI disabled");
        }

        FixPlan raw = client.generateFixPlan(owner, repo, runId, baseBranch, blocks);

        System.out.println("[AI][runId=" + runId + "] OpenAI returned confidence=" + raw.confidence());
        System.out.println("[AI][runId=" + runId + "] OpenAI returned patches=" + (raw.patches() == null ? 0 : raw.patches().size()));

        FixPlan sanitized = guard.sanitize(raw);

        int kept = (sanitized == null || sanitized.patches() == null) ? 0 : sanitized.patches().size();
        System.out.println("[AI][runId=" + runId + "] After sanitize patches=" + kept);

        if (sanitized == null || kept == 0) {
            return FixPlan.empty(owner, repo, runId, baseBranch, "AI plan sanitized to empty (guard blocked)");
        }

        if (sanitized.confidence() < minConfidence) {
            System.out.println("[AI][runId=" + runId + "] Confidence too low (" + sanitized.confidence() + " < " + minConfidence + ")");
            return FixPlan.empty(owner, repo, runId, baseBranch, "AI confidence too low");
        }

        System.out.println("[AI][runId=" + runId + "] Plan accepted ✅");
        return sanitized;
    }
}