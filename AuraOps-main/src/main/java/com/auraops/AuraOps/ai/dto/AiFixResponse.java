package com.auraops.AuraOps.ai.dto;

import java.util.ArrayList;
import java.util.List;

public class AiFixResponse {
    public String summary;
    public double confidence;
    public List<String> rootCauses = new ArrayList<>();
    public List<AiFixChange> changes = new ArrayList<>();
    public List<String> notes = new ArrayList<>();

    public AiFixResponse() {}
}