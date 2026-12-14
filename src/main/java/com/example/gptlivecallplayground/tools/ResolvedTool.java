package com.example.gptlivecallplayground.tools;

/** An enabled database definition and the id of the AI Agent Lookup that answers it (null when it has none). */
public record ResolvedTool(ToolDefinition definition, Long lookupId) {
}
