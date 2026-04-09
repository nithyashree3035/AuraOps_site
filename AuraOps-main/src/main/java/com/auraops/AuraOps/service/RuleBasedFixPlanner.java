package com.auraops.AuraOps.service;

import java.util.List;

public class RuleBasedFixPlanner {

    public FixPlan buildPlan(String owner, String repo, long runId, List<ErrorBlock> blocks) {

        FixPlan.Builder b = FixPlan.builder(owner, repo, runId)
                .baseBranch("main")
                .newBranch("auraops-auto-fix-" + runId)
                .prTitle("Auto-fix: CI build failure")
                .prBody("Auto-generated fix for GitHub Actions failure.\nRun ID: " + runId)
                .confidence(0.55);

        for (ErrorBlock e : blocks) {
            String snip = (e.snippet() == null) ? "" : e.snippet();

            if (snip.contains("spring-boot-starter-webbbmvc")) {
                b.addPatch(Patch.replace(
                        "pom.xml",
                        "fix: correct spring dependency typo",
                        "spring-boot-starter-webbbmvc",
                        "spring-boot-starter-webmvc"
                ));
            }

            if (snip.contains("Could not find artifact") && snip.contains("webbbmvc")) {
                b.addPatch(Patch.replace(
                        "pom.xml",
                        "fix: correct artifact name",
                        "webbbmvc",
                        "webmvc"
                ));
            }
        }

        return b.build();
    }
}