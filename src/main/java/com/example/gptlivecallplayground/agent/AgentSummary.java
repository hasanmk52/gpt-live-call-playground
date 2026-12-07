package com.example.gptlivecallplayground.agent;

import java.util.List;

/** One row of the AI Agent Call list. */
public record AgentSummary(Long id, String name, String description, String liveModel, String voice,
                           String backendModel, String reasoningEffort, List<String> contexts, List<String> tools) {
}
