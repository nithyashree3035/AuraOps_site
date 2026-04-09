package com.auraops.AuraOps.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.auraops.AuraOps.service.GitHubActionsService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class GithubWebhookController {

    private final ObjectMapper mapper;
    private final GitHubActionsService gitHubActionsService;

    public GithubWebhookController(ObjectMapper mapper, GitHubActionsService gitHubActionsService) {
        this.mapper = mapper;
        this.gitHubActionsService = gitHubActionsService;
    }

    @PostMapping("/webhook/github")
    public ResponseEntity<String> handleGithubWebhook(
            @RequestHeader(value = "X-GitHub-Event", required = false) String eventType,
            @RequestBody String payload
    ) {
        try {
            JsonNode root = mapper.readTree(payload);

            System.out.println("Webhook received! Event=" + eventType);

            // ✅ Only act on workflow_run (recommended)
            if (!"workflow_run".equals(eventType)) {
                return ResponseEntity.ok("Ignored: not workflow_run");
            }

            String action = root.path("action").asText("");
            if (!"completed".equals(action)) {
                return ResponseEntity.ok("Ignored: workflow_run not completed");
            }

            String conclusion = root.path("workflow_run").path("conclusion").asText("");
            if (!"failure".equals(conclusion)) {
                return ResponseEntity.ok("Ignored: conclusion=" + conclusion);
            }

            String fullRepo = root.path("repository").path("full_name").asText(""); // owner/repo
            long runId = root.path("workflow_run").path("id").asLong(0);

            if (fullRepo.isBlank() || runId == 0) {
                return ResponseEntity.badRequest().body("Missing repo/runId");
            }

            // ✅ This is your next step: fetch logs + start agent
            gitHubActionsService.handleFailedRun(fullRepo, runId);

            return ResponseEntity.ok("Accepted failure: " + fullRepo + " runId=" + runId);

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("Error");
        }
    }
}