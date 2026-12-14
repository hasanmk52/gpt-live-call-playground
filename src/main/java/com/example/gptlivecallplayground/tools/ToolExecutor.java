package com.example.gptlivecallplayground.tools;

import com.example.gptlivecallplayground.lookup.LookupContext;
import com.example.gptlivecallplayground.lookup.LookupExecutor;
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
 * Runs a named tool: allowed? → resolve → parse arguments → validate against the stored JSON schema → run the tool's
 * AI Agent Lookup → wrap. Independent of GPT-Live. Never throws: every failure becomes an error result the model can
 * explain to the caller.
 *
 * <p>Error codes: {@code unknown_tool}, {@code lookup_unavailable}, {@code invalid_arguments}, {@code upstream_error}
 * (here) plus {@code timeout} from the lookup itself and {@code limit_reached} from the call's lookup budget.
 */
@Component
public class ToolExecutor {
    private static final Logger log = LoggerFactory.getLogger(ToolExecutor.class);

    private final ToolRegistry registry;
    private final ArgumentValidator validator;
    private final LookupExecutor lookups;
    private final JsonMapper mapper;

    public ToolExecutor(ToolRegistry registry, ArgumentValidator validator, LookupExecutor lookups, JsonMapper mapper) {
        this.registry = registry;
        this.validator = validator;
        this.lookups = lookups;
        this.mapper = mapper;
    }

    /**
     * @param allowedTools names exposed to this session (null = no restriction); anything else is rejected
     * @param context      the customer and phone number of the call; lookups take {@code customerId}/{@code msisdn} from here
     */
    public ToolResult execute(String toolName, String argumentsJson, Set<String> allowedTools, LookupContext context) {
        if (toolName == null || toolName.isBlank()) {
            return error("unknown_tool", "The function call has no name.");
        }
        if (allowedTools != null && !allowedTools.contains(toolName)) {
            return error("unknown_tool", "Tool '" + toolName + "' is not available in this session.");
        }
        Optional<ResolvedTool> resolved = registry.resolve(toolName);
        if (resolved.isEmpty()) {
            return error("unknown_tool", "Tool '" + toolName + "' is not registered or is disabled.");
        }
        Long lookupId = resolved.get().lookupId();
        if (lookupId == null) {
            return error("lookup_unavailable", "Tool '" + toolName + "' has no lookup.");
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
            return error("upstream_error", "The tool definition is invalid.");
        }
        if (!problems.isEmpty()) {
            return error("invalid_arguments", String.join(" ", problems));
        }

        try {
            ObjectNode output = lookups.execute(lookupId, arguments, context);
            boolean ok = output.path("ok").asBoolean(false);
            String code = ok ? null : output.path("error").path("code").asString(null);
            return new ToolResult(ok, mapper.writeValueAsString(output), code, lookupId);
        } catch (RuntimeException e) {
            log.error("Tool {} failed", toolName, e);
            return error("upstream_error", "The tool failed unexpectedly.");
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
