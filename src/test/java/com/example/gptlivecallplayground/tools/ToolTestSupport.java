package com.example.gptlivecallplayground.tools;

import com.example.gptlivecallplayground.lookup.LookupExecutor;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Shared helpers to build definitions, registries and executors without a database. */
public final class ToolTestSupport {
    public static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** The id every test definition gets as its lookup; {@link #lookups} answers for it. */
    public static final Long LOOKUP_ID = 1L;

    public static final String PACKAGE_SCHEMA = """
            {"type":"object","properties":{"package_name":{"type":"string","description":"Package"}},
             "required":["package_name"],"additionalProperties":false}""";

    private ToolTestSupport() {
    }

    public static ToolDefinition definition(String name, String schema, boolean enabled, Long lookupId) {
        ToolDefinition tool = new ToolDefinition(name);
        tool.setName(name);
        tool.setDescription("");
        tool.setWhatItDoes("Does " + name + ".");
        tool.setUseWhen("the customer asks about " + name);
        tool.setToolType(ToolType.LOOKUP);
        tool.setParametersSchema(schema);
        tool.setEnabled(enabled);
        tool.setLookupId(lookupId);
        return tool;
    }

    public static ToolDefinition definition(String name, String schema, boolean enabled) {
        return definition(name, schema, enabled, LOOKUP_ID);
    }

    public static ToolDefinition definition(String name) {
        return definition(name, PACKAGE_SCHEMA, true);
    }

    /** A definition that is enabled but has no lookup selected: it is not exposed and cannot run. */
    public static ToolDefinition definitionWithoutLookup(String name) {
        return definition(name, PACKAGE_SCHEMA, true, null);
    }

    public static ToolRegistry registry(List<ToolDefinition> definitions) {
        ToolDefinitionRepository repository = mock(ToolDefinitionRepository.class);
        when(repository.findAllByOrderByNameAsc()).thenReturn(definitions);
        when(repository.findByTechnicalName(anyString())).thenAnswer(call -> definitions.stream()
                .filter(d -> d.getTechnicalName().equals(call.getArgument(0))).findFirst());
        return new ToolRegistry(repository, MAPPER);
    }

    public static ToolExecutor executor(ToolRegistry registry, LookupExecutor lookups) {
        return new ToolExecutor(registry, new ArgumentValidator(), lookups, MAPPER);
    }

    /** The result shape of a lookup that found something. */
    public static ObjectNode found(ObjectNode result) {
        ObjectNode node = MAPPER.createObjectNode();
        node.put("ok", true);
        node.put("found", true);
        node.set("result", result);
        return node;
    }
}
