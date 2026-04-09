package com.auraops.AuraOps.ai;

public final class OpenAiSchemas {

    private OpenAiSchemas() {}

    /**
     * Strict JSON schema for AI fix output.
     * We keep it as a string so you don't depend on any schema libs.
     */
    public static final String FIX_PLAN_JSON_SCHEMA = """
    {
      "name": "auraops_fix_plan",
      "strict": true,
      "schema": {
        "type": "object",
        "additionalProperties": false,
        "properties": {
          "summary": { "type": "string" },
          "confidence": { "type": "number", "minimum": 0, "maximum": 1 },
          "rootCauses": {
            "type": "array",
            "items": { "type": "string" }
          },
          "changes": {
            "type": "array",
            "items": {
              "type": "object",
              "additionalProperties": false,
              "properties": {
                "filePath": { "type": "string" },
                "rationale": { "type": "string" },
                "unifiedDiff": { "type": "string" }
              },
              "required": ["filePath","rationale","unifiedDiff"]
            }
          },
          "notes": {
            "type": "array",
            "items": { "type": "string" }
          }
        },
        "required": ["summary","confidence","rootCauses","changes"]
      }
    }
    """;
}