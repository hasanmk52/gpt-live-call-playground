package com.example.gptlivecallplayground.tools;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Runs a named tool: resolve → parse arguments → validate against the stored JSON schema → execute → wrap.
 * Independent of GPT-Live. Never throws: every failure becomes an error result the model can explain to the caller.
 */
@Component
public class ToolExecutor {
    private static final Logger log = LoggerFactory.getLogger(ToolExecutor.class);

    private final ToolRegistry registry;
    private final ArgumentValidator validator;
    private final JsonMapper mapper;

    public ToolExecutor(ToolRegistry registry, ArgumentValidator validator, JsonMapper mapper) {
        this.registry = registry;
        this.validator = validator;
        this.mapper = mapper;
    }

    /**
     * @param allowedTools names exposed to this session (null = no restriction); anything else is rejected even if
     *                     a handler exists
     */
    public ToolResult execute(String toolName, String argumentsJson, Set<String> allowedTools) {
        if (toolName == null || toolName.isBlank()) {
            return error("invalid_call", "The function call has no name.");
        }
        if (allowedTools != null && !allowedTools.contains(toolName)) {
            return error("tool_not_available", "Tool '" + toolName + "' is not available in this session.");
        }
        Optional<ResolvedTool> resolved = registry.resolve(toolName);
        if (resolved.isEmpty()) {
            return error("unknown_tool", "Tool '" + toolName + "' is not registered or is disabled.");
        }

        JsonNode arguments;
        try {
            arguments = (argumentsJson == null || argumentsJson.isBlank())
                    ? mapper.createObjectNode() : mapper.readTree(argumentsJson);
        } catch (RuntimeException e) {
            return error("invalid_arguments", "Arguments are not valid JSON: " + e.getMessage());
        }

        List<String> problems;
        try {
            problems = validator.validate(mapper.readTree(resolved.get().definition().getParametersSchema()), arguments);
        } catch (RuntimeException e) {
            log.error("Stored schema for tool {} is invalid", toolName, e);
            return error("invalid_tool_definition", "The tool definition is invalid: " + e.getMessage());
        }
        if (!problems.isEmpty()) {
            return error("invalid_arguments", String.join(" ", problems));
        }

        try {
            JsonNode result = resolved.get().handler().execute(arguments);
            ObjectNode envelope = mapper.createObjectNode();
            envelope.put("ok", true);
            envelope.set("result", result);
            return new ToolResult(true, mapper.writeValueAsString(envelope), null);
        } catch (ToolException e) {
            return error(e.code(), e.getMessage());
        } catch (RuntimeException e) {
            log.error("Tool {} failed", toolName, e);
            return error("tool_failed", "The tool failed unexpectedly.");
        }
    }

    public ToolResult error(String code, String message) {
        ObjectNode envelope = mapper.createObjectNode();
        envelope.put("ok", false);
        ObjectNode error = envelope.putObject("error");
        error.put("code", code);
        error.put("message", message);
        return new ToolResult(false, mapper.writeValueAsString(envelope), code);
    }
}
