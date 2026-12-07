package com.example.gptlivecallplayground.tools;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.*;

/**
 * Maps tool definitions stored in PostgreSQL to Java handlers. Only definitions that are enabled AND have a handler
 * are ever exposed to GPT-Live or executed.
 */
@Component
public class ToolRegistry {

    private final Map<String, ToolHandler> handlers;
    private final ToolDefinitionRepository repository;
    private final JsonMapper mapper;

    public ToolRegistry(List<ToolHandler> handlerBeans, ToolDefinitionRepository repository, JsonMapper mapper) {
        Map<String, ToolHandler> byName = new LinkedHashMap<>();
        for (ToolHandler handler : handlerBeans) {
            if (byName.put(handler.toolName(), handler) != null) {
                throw new IllegalStateException("Duplicate tool handler for '" + handler.toolName() + "'");
            }
        }
        this.handlers = Collections.unmodifiableMap(byName);
        this.repository = repository;
        this.mapper = mapper;
    }

    public boolean hasHandler(String toolName) {
        return handlers.containsKey(toolName);
    }

    public Set<String> handlerNames() {
        return handlers.keySet();
    }

    /** Resolves an enabled definition with a handler; empty when unknown, disabled or without handler. */
    public Optional<ResolvedTool> resolve(String toolName) {
        ToolHandler handler = handlers.get(toolName);
        if (handler == null) {
            return Optional.empty();
        }
        return repository.findByTechnicalName(toolName)
                .filter(ToolDefinition::isEnabled)
                .map(definition -> new ResolvedTool(definition, handler));
    }

    /** All definitions that can actually be used right now. */
    public List<ToolDefinition> exposedTools() {
        return repository.findAllByOrderByNameAsc().stream().filter(this::isExposed).toList();
    }

    public boolean isExposed(ToolDefinition definition) {
        return definition.isEnabled() && handlers.containsKey(definition.getTechnicalName());
    }

    /** Builds the Responses-API function tool list for the given selection, dropping anything without a handler. */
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
