package com.auraops.AuraOps.ai;

import com.auraops.AuraOps.service.ErrorBlock;
import com.auraops.AuraOps.service.FixPlan;
import com.auraops.AuraOps.service.Patch;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class OpenAiClient {

    @Value("${openai.apiKey:}")
    private String apiKey;

    @Value("${openai.baseUrl:https://api.openai.com/v1}")
    private String baseUrl;

    @Value("${openai.model:gpt-5}")
    private String model;

    @Value("${openai.timeoutSeconds:30}")
    protected int timeoutSeconds;

    private String overrideApiKey;
    private String overrideBaseUrl;
    private String overrideModel;

    private final ObjectMapper mapper = new ObjectMapper();
    private final RestTemplate restTemplate;

    public OpenAiClient() {
        this.restTemplate = buildRestTemplate(30);
    }

    public OpenAiClient(String apiKey, String baseUrl, String model, Duration timeout) {
        this.overrideApiKey = apiKey;
        this.overrideBaseUrl = baseUrl;
        this.overrideModel = model;

        int seconds = 30;
        if (timeout != null) {
            seconds = (int) Math.max(5, timeout.getSeconds());
        }
        this.timeoutSeconds = seconds;
        this.restTemplate = buildRestTemplate(seconds);
    }

    private RestTemplate buildRestTemplate(int seconds) {
        int ms = seconds * 1000;

        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(ms);
        f.setReadTimeout(ms);

        return new RestTemplate(f);
    }

    public FixPlan generateFixPlan(
            String owner,
            String repo,
            long runId,
            String baseBranch,
            List<ErrorBlock> blocks
    ) {
        String key = (overrideApiKey != null && !overrideApiKey.isBlank()) ? overrideApiKey : apiKey;
        String urlBase = (overrideBaseUrl != null && !overrideBaseUrl.isBlank()) ? overrideBaseUrl : baseUrl;
        String useModel = (overrideModel != null && !overrideModel.isBlank()) ? overrideModel : model;

        if (key == null || key.isBlank()) {
            return FixPlan.empty(owner, repo, runId, baseBranch, "OpenAI API key missing");
        }

        try {
            String prompt = buildPrompt(owner, repo, runId, baseBranch, blocks);
                ObjectNode body = mapper.createObjectNode();

                body.put("model", useModel);
                body.put("max_output_tokens", 2000);

                // reduce reasoning tokens
                ObjectNode reasoning = mapper.createObjectNode();
                reasoning.put("effort", "low");
                body.set("reasoning", reasoning);

                // enforce text output
                ObjectNode textNode = mapper.createObjectNode();
                ObjectNode format = mapper.createObjectNode();
                format.put("type", "text");
                textNode.set("format", format);
                body.set("text", textNode);

                // input
                ArrayNode inputArr = mapper.createArrayNode();
                ObjectNode msg = mapper.createObjectNode();
                msg.put("role", "user");

                ArrayNode contentArr = mapper.createArrayNode();
                ObjectNode contentItem = mapper.createObjectNode();

                contentItem.put("type", "input_text");
                contentItem.put("text", prompt);

                contentArr.add(contentItem);
                msg.set("content", contentArr);
                inputArr.add(msg);

                body.set("input", inputArr);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.setBearerAuth(key);

            String url = urlBase + "/responses";

            ResponseEntity<String> resp = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    new HttpEntity<>(body.toString(), headers),
                    String.class
            );

            System.out.println("[AI][runId=" + runId + "] OPENAI RAW RESPONSE:");
            System.out.println(resp.getBody());

            if (!resp.getStatusCode().is2xxSuccessful() || resp.getBody() == null) {
                return FixPlan.empty(owner, repo, runId, baseBranch,
                        "OpenAI call failed: " + resp.getStatusCode());
            }

            String jsonText = extractOutputText(resp.getBody());
            if (jsonText == null || jsonText.isBlank()) {
                return FixPlan.empty(owner, repo, runId, baseBranch, "OpenAI returned empty output_text");
            }

            return parseFixPlanJson(owner, repo, runId, baseBranch, jsonText);

        } catch (HttpClientErrorException e) {
            System.out.println("[AI][runId=" + runId + "] OPENAI HTTP ERROR: " + e.getStatusCode());
            System.out.println("[AI][runId=" + runId + "] OPENAI ERROR BODY:");
            System.out.println(e.getResponseBodyAsString());

            return FixPlan.empty(owner, repo, runId, baseBranch,
                    "OpenAI HTTP error: " + e.getStatusCode() + " body=" + safeTrim(e.getResponseBodyAsString(), 600));
        } catch (Exception e) {
            e.printStackTrace();
            return FixPlan.empty(owner, repo, runId, baseBranch, "OpenAI exception: " + e.getMessage());
        }
    }

    private String buildPrompt(String owner, String repo, long runId, String baseBranch, List<ErrorBlock> blocks) {
        StringBuilder sb = new StringBuilder();

        sb.append("""
You are AuraOps AutoFix Planner.

Return ONLY JSON. No markdown. No explanations.

Output format:
{
  "summary":"text",
  "confidence":0.0,
  "patches":[
    {"path":"file","commitMessage":"msg","op":"REPLACE","find":"text","replace":"text"}
  ]
}

Rules:
- Only use op=REPLACE.
- Prefer fixing pom.xml dependency typos.
- If you see 'spring-boot-starter-webmoviemvc', replace it with 'spring-boot-starter-web'.
- patches must be minimal and safe.
- If unsure, patches: [] and confidence low.

Repo: """);
        sb.append(owner).append("/").append(repo).append("\n");
        sb.append("RunId: ").append(runId).append("\n");
        sb.append("BaseBranch: ").append(baseBranch).append("\n\n");

        sb.append("Error blocks:\n");
        if (blocks != null) {
            int i = 1;
            for (ErrorBlock b : blocks) {
                sb.append("\n--- ErrorBlock #").append(i++).append(" (").append(b.type()).append(") ---\n");
                sb.append(b.snippet()).append("\n");
            }
        }

        return sb.toString();
    }

    private String extractOutputText(String rawResponseJson) throws Exception {
        JsonNode root = mapper.readTree(rawResponseJson);

        // root.output[] -> content[] -> {type:"output_text", text:"..."}
        JsonNode output = root.path("output");
        if (output.isArray()) {
            for (JsonNode outItem : output) {
                JsonNode content = outItem.path("content");
                if (content.isArray()) {
                    for (JsonNode c : content) {
                        if ("output_text".equals(c.path("type").asText(""))) {
                            return c.path("text").asText("");
                        }
                    }
                }
            }
        }

        // fallback
        JsonNode ot = root.path("output_text");
        if (!ot.isMissingNode()) return ot.asText("");

        return null;
    }

    private FixPlan parseFixPlanJson(String owner, String repo, long runId, String baseBranch, String jsonText) throws Exception {
        JsonNode root = mapper.readTree(jsonText);

        String summary = root.path("summary").asText("AI plan");
        double confidence = root.path("confidence").asDouble(0.10);

        List<Patch> patches = new ArrayList<>();
        JsonNode arr = root.path("patches");
        if (arr.isArray()) {
            for (JsonNode p : arr) {
                String path = p.path("path").asText("").trim();
                String commitMessage = p.path("commitMessage").asText("auto-fix").trim();
                String op = p.path("op").asText("REPLACE").trim();
                String find = p.path("find").asText("");
                String replace = p.path("replace").asText("");

                if (path.isBlank() || find.isBlank()) continue;
                if (!"REPLACE".equalsIgnoreCase(op)) continue;

                patches.add(Patch.replace(path, commitMessage, find, replace));
            }
        }

        String newBranch = "auraops-ai-fix-" + runId;
        String prTitle = "AI Auto-fix: " + summary;
        String prBody = "AI generated fix plan.\n\nRun ID: " + runId + "\nConfidence: " + confidence;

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

    private static String safeTrim(String s, int max) {
        if (s == null) return "";
        if (s.length() <= max) return s;
        return s.substring(0, max) + "...(truncated)";
    }
}