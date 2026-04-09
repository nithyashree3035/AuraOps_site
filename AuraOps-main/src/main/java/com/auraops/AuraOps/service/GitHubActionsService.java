package com.auraops.AuraOps.service;

import com.auraops.AuraOps.ai.AiFixExceptions;
import com.auraops.AuraOps.ai.AiFixGuard;
import com.auraops.AuraOps.ai.AiFixPlanner;
import com.auraops.AuraOps.ai.OpenAiClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class GitHubActionsService {

    // -------------------------
    // GitHub
    // -------------------------
    @Value("${github.token}")
    private String githubToken;

    private final RestTemplate restTemplate = new RestTemplate();

    // Prevent duplicate processing of the same run
    private final Set<Long> processingRunIds = ConcurrentHashMap.newKeySet();

    private final GitHubPRService prService;
    private final ErrorExtractor extractor = new ErrorExtractor();
    private final RuleBasedFixPlanner fixPlanner = new RuleBasedFixPlanner();

    // -------------------------
    // OpenAI AutoFix (NEW)
    // -------------------------
    private final boolean aiEnabled;
    private final double aiMinConfidence;
    private final AiFixPlanner aiFixPlanner;

    public GitHubActionsService(
            GitHubPRService prService,

            // OpenAI config (add these to application.properties)
            @Value("${aifix.enabled:true}") boolean aiEnabled,
            @Value("${aifix.minConfidence:0.55}") double aiMinConfidence,
            @Value("${aifix.maxFilesChanged:5}") int aiMaxFilesChanged,
            @Value("${aifix.blocklistPaths:.github/workflows/,infra/,secrets/,k8s/,terraform/}") String blocklistPathsCsv,

            @Value("${openai.apiKey:}") String openaiApiKey,
            @Value("${openai.baseUrl:https://api.openai.com/v1}") String openaiBaseUrl,
            @Value("${openai.model:gpt-5}") String openaiModel,
            @Value("${openai.timeoutSeconds:30}") int openaiTimeoutSeconds
    ) {
        this.prService = prService;

        this.aiEnabled = aiEnabled;
        this.aiMinConfidence = aiMinConfidence;

        // Build AI planner (safe even if disabled; it won't be used)
        List<String> blocklist = Arrays.stream(blocklistPathsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();

        AiFixGuard guard = new AiFixGuard(blocklist, aiMaxFilesChanged);
        OpenAiClient client = new OpenAiClient(
                openaiApiKey,
                openaiBaseUrl,
                openaiModel,
                Duration.ofSeconds(openaiTimeoutSeconds)
        );

        this.aiFixPlanner = new AiFixPlanner(client, guard, aiEnabled, aiMinConfidence);
    }

    public void handleFailedRun(String fullRepo, long runId) {

        if (!processingRunIds.add(runId)) {
            System.out.println("Skipping duplicate runId=" + runId);
            return;
        }

        try {
            String[] parts = fullRepo.split("/");
            String owner = parts[0];
            String repo = parts[1];

            System.out.println("🔥 Handling failed run: " + owner + "/" + repo + " runId=" + runId);

            // 1) Download logs ZIP
            byte[] zipBytes = downloadRunLogsZip(owner, repo, runId);

            // 2) Unzip logs to text
            String logs = unzipToText(zipBytes);

            // 3) Extract MULTIPLE error blocks
            var blocks = extractor.extractAll(logs);

            System.out.println("\n================ MULTI ERROR BLOCKS =================\n");
            for (int i = 0; i < blocks.size(); i++) {
                System.out.println("---- ErrorBlock #" + (i + 1) + " (" + blocks.get(i).type() + ") ----");
                System.out.println(blocks.get(i).snippet());
                System.out.println();
            }
            System.out.println("\n=====================================================\n");

            // 4) Build FixPlan (RuleBased first; OpenAI fallback)
            FixPlan plan = buildPlanWithAiFallback(owner, repo, runId, blocks, logs);

            if (plan == null || plan.patches() == null || plan.patches().isEmpty()) {
                System.out.println("✅ No auto-fix available for this run.");
                return;
            }

            // 5) Apply plan: branch + commits + PR
            String prUrl = prService.applyFixPlan(plan);

            System.out.println("✅ Auto-fix result: " + prUrl);

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            processingRunIds.remove(runId);
        }
    }

    /**
     * RuleBased first -> if no patches, try OpenAI (strict JSON output) to propose diffs.
     */
    private FixPlan buildPlanWithAiFallback(
        String owner,
        String repo,
        long runId,
        List<ErrorBlock> blocks,
            String logs
    ) {

        // 1) Rule-based planner
        FixPlan ruleBased = fixPlanner.buildPlan(owner, repo, runId, blocks);

        if (ruleBased != null && ruleBased.patches() != null && !ruleBased.patches().isEmpty()) {
            System.out.println("🧠 Using RuleBasedFixPlanner patches.");
            return ruleBased;
        }

        // 2) AI fallback
        if (!aiEnabled) {
            System.out.println("🤖 AI AutoFix disabled (aifix.enabled=false).");
            return ruleBased;
        }

        try {

            String baseBranch = "main";

            System.out.println("🤖 Calling AI planner...");
            System.out.println("Owner: " + owner);
            System.out.println("Repo: " + repo);
            System.out.println("RunId: " + runId);
            System.out.println("Blocks: " + blocks.size());

            FixPlan aiPlan = aiFixPlanner.plan(
                    owner,
                    repo,
                    runId,
                    baseBranch,
                    blocks
            );

            System.out.println("🤖 OpenAI plan confidence=" + aiPlan.confidence());

            return aiPlan;

        } catch (AiFixExceptions.AiLowConfidenceException e) {
            System.out.println("🤖 AI skipped: " + e.getMessage());
            return ruleBased;

        } catch (AiFixExceptions.AiBlockedPatchException e) {
            System.out.println("🛡️ AI plan blocked: " + e.getMessage());
            return ruleBased;

        } catch (AiFixExceptions.AiDisabledException e) {
            System.out.println("🤖 AI disabled: " + e.getMessage());
            return ruleBased;

        } catch (Exception e) {
            System.out.println("🤖 AI failed: " + e.getMessage());
            e.printStackTrace();
            return ruleBased;
        }
    }
    /**
     * Keep this simple. Later you can fetch repo tree / pom.xml / workflow content and add here.
     */
    private String buildRepoContextHint(String owner, String repo, long runId) {
        return """
Repo: %s/%s
RunId: %d

Guidance:
- Prefer minimal fixes (pom.xml deps/plugins, build config, imports, null checks).
- Do NOT propose secrets, CI permission escalation, or workflow token changes.
""".formatted(owner, repo, runId);
    }

    /**
     * Avoid sending huge logs to OpenAI. Keep last N chars (usually most relevant).
     */
    private String trimLogsForAi(String logs, int maxChars) {
        if (logs == null) return "";
        if (logs.length() <= maxChars) return logs;
        return logs.substring(logs.length() - maxChars);
    }

    /**
     * Download GitHub Actions run logs (ZIP)
     */
    private byte[] downloadRunLogsZip(String owner, String repo, long runId) {

        String url = "https://api.github.com/repos/" + owner + "/" + repo + "/actions/runs/" + runId + "/logs";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(githubToken);
        headers.set("Accept", "application/vnd.github+json");
        headers.set("X-GitHub-Api-Version", "2022-11-28");

        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<byte[]> resp = restTemplate.exchange(
                url,
                HttpMethod.GET,
                entity,
                byte[].class
        );

        if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
            throw new RuntimeException("Failed to download logs. Status=" + resp.getStatusCode());
        }

        return resp.getBody();
    }

    /**
     * Unzip GitHub log archive to plain text
     */
    private String unzipToText(byte[] zipBytes) {

        StringBuilder sb = new StringBuilder();

        try (
                ByteArrayInputStream bais = new ByteArrayInputStream(zipBytes);
                ZipInputStream zis = new ZipInputStream(bais)
        ) {

            ZipEntry entry;

            while ((entry = zis.getNextEntry()) != null) {

                sb.append("\n\n==== ")
                        .append(entry.getName())
                        .append(" ====\n");

                sb.append(new String(zis.readAllBytes(), StandardCharsets.UTF_8));
            }

        } catch (Exception e) {
            throw new RuntimeException("Failed to unzip logs", e);
        }

        return sb.toString();
    }
}