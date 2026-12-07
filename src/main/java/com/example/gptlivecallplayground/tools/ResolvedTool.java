package com.example.gptlivecallplayground.tools;

/** A database definition paired with the Java handler that implements it. */
public record ResolvedTool(ToolDefinition definition, ToolHandler handler) {
}
