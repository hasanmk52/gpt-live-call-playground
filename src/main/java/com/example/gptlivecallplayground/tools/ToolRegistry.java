package com.example.gptlivecallplayground.tools;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Tool definitions stored in PostgreSQL. A tool is only exposed to GPT-Live (and only executed) when it is enabled AND
 * has an AI Agent Lookup selected; the lookup says how its answer is obtained.
 */
@Component
public class ToolRegistry {

    private final ToolDefinitionRepository repository;
    private final JsonMapper mapper;

    public ToolRegistry(ToolDefinitionRepository repository, JsonMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    /** Resolves an enabled definition; empty when unknown or disabled. {@code lookupId} is null when it has no lookup. */
    public Optional<ResolvedTool> resolve(String toolName) {
        return repository.findByTechnicalName(toolName)
                .filter(ToolDefinition::isEnabled)
                .map(definition -> new ResolvedTool(definition, definition.getLookupId()));
    }

    /** All definitions that can actually be used right now. */
    public List<ToolDefinition> exposedTools() {
        return repository.findAllByOrderByNameAsc().stream().filter(this::isExposed).toList();
    }

    public boolean isExposed(ToolDefinition definition) {
        return definition.isEnabled() && definition.getLookupId() != null;
    }

    /** Builds the Responses-API function tool list for the given selection, dropping anything without a lookup. */
    public List<ObjectNode> responsesTools(Collection<ToolDefinition> selected) {
        return selected.stream()
                .filter(this::isExposed)
                .sorted(Comparator.comparing(ToolDefinition::getName))
                .map(this::toResponsesTool)
                .toList();
    }

    public ObjectNode toResponsesTool(ToolDefinition definition) {
        ObjectNode tool = mapper.createObjectNode();
        tool.put("type", "function");
        tool.put("name", definition.getTechnicalName());
        tool.put("description", describe(definition));
        tool.set("parameters", parseSchema(definition));
        return tool;
    }

    /** The text the model reads: what it does + when to use it (names and admin descriptions stay private). */
    public static String describe(ToolDefinition definition) {
        String text = definition.getWhatItDoes().strip();
        if (definition.getUseWhen() != null && !definition.getUseWhen().isBlank()) {
            text += " Use it when: " + definition.getUseWhen().strip();
        }
        return text;
    }

    private JsonNode parseSchema(ToolDefinition definition) {
        return mapper.readTree(definition.getParametersSchema());
    }
}
