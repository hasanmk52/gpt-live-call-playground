package com.example.gptlivecallplayground.tools;

import tools.jackson.databind.JsonNode;

/**
 * Java implementation of a backend tool. Register a new tool by (1) implementing this interface as a Spring bean and
 * (2) adding a matching row to {@code backend_tool} (or using the Backend tools screen). Nothing in the GPT-Live
 * delegation code needs to change.
 */
public interface ToolHandler {

    /** Technical name; must equal {@code backend_tool.technical_name}. */
    String toolName();

    /**
     * Runs the tool with already validated arguments.
     *
     * @return the JSON result sent back to the model
     * @throws ToolException for expected business failures such as "package not found"
     */
    JsonNode execute(JsonNode arguments);
}
