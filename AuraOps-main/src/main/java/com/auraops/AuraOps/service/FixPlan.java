package com.auraops.AuraOps.service;

import java.util.ArrayList;
import java.util.List;

public record FixPlan(
        String owner,
        String repo,
        long runId,
        String baseBranch,
        String newBranch,
        String prTitle,
        String prBody,
        List<Patch> patches,
        double confidence
) {

    // ----------------------------
    // Builder (useful for rule-based + AI plans)
    // ----------------------------
    public static Builder builder(String owner, String repo, long runId) {
        return new Builder(owner, repo, runId);
    }

    // ----------------------------
    // Empty plan helper
    // ----------------------------
    public static FixPlan empty(String owner, String repo, long runId, String baseBranch, String reason) {
        String safeOwner = (owner == null || owner.isBlank()) ? "unknown" : owner;
        String safeRepo = (repo == null || repo.isBlank()) ? "unknown" : repo;
        String safeBase = (baseBranch == null || baseBranch.isBlank()) ? "main" : baseBranch;

        return new FixPlan(
                safeOwner,
                safeRepo,
                runId,
                safeBase,
                "auraops-ai-skip-" + runId,
                "AI: no safe auto-fix",
                (reason == null ? "" : reason),
                List.of(),
                0.0
        );
    }

    public static final class Builder {
        private final String owner;
        private final String repo;
        private final long runId;

        private String baseBranch = "main";
        private String newBranch;
        private String prTitle = "Auto-fix";
        private String prBody = "";
        private final List<Patch> patches = new ArrayList<>();
        private double confidence = 0.0;

        private Builder(String owner, String repo, long runId) {
            this.owner = owner;
            this.repo = repo;
            this.runId = runId;
            this.newBranch = "auraops-auto-fix-" + runId;
        }

        public Builder baseBranch(String baseBranch) {
            if (baseBranch != null && !baseBranch.isBlank()) {
                this.baseBranch = baseBranch;
            }
            return this;
        }

        public Builder newBranch(String newBranch) {
            if (newBranch != null && !newBranch.isBlank()) {
                this.newBranch = newBranch;
            }
            return this;
        }

        public Builder prTitle(String prTitle) {
            if (prTitle != null) this.prTitle = prTitle;
            return this;
        }

        public Builder prBody(String prBody) {
            if (prBody != null) this.prBody = prBody;
            return this;
        }

        /** ✅ Needed by AiFixMergePlanner (your error showed addPatches missing before) */
        public Builder addPatches(List<Patch> patches) {
            if (patches != null) this.patches.addAll(patches);
            return this;
        }

        public Builder addPatch(Patch patch) {
            if (patch != null) this.patches.add(patch);
            return this;
        }

        public Builder patches(List<Patch> patches) {
            this.patches.clear();
            if (patches != null) this.patches.addAll(patches);
            return this;
        }

        public Builder confidence(double confidence) {
            this.confidence = confidence;
            return this;
        }

        public FixPlan build() {
            return new FixPlan(
                    owner,
                    repo,
                    runId,
                    baseBranch,
                    newBranch,
                    prTitle,
                    prBody,
                    List.copyOf(patches),
                    confidence
            );
        }
    }
}