package com.example.gptlivecallplayground.tools;

import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Shared helpers to build definitions, registries and executors without a database. */
public final class ToolTestSupport {
    public static final JsonMapper MAPPER = JsonMapper.builder().build();

    public static final String PACKAGE_SCHEMA = """
            {"type":"object","properties":{"package_name":{"type":"string","description":"Package"}},
             "required":["package_name"],"additionalProperties":false}""";

    private ToolTestSupport() {
    }

    public static ToolDefinition definition(String name, String schema, boolean enabled) {
        ToolDefinition tool = new ToolDefinition(name);
        tool.setName(name);
        tool.setDescription("");
        tool.setWhatItDoes("Does " + name + ".");
        tool.setUseWhen("the customer asks about " + name);
        tool.setToolType(ToolType.LOOKUP);
        tool.setParametersSchema(schema);
        tool.setEnabled(enabled);
        return tool;
    }

    public static ToolDefinition definition(String name) {
        return definition(name, PACKAGE_SCHEMA, true);
    }

    public static ToolRegistry registry(List<ToolDefinition> definitions, ToolHandler... handlers) {
        ToolDefinitionRepository repository = mock(ToolDefinitionRepository.class);
        when(repository.findAllByOrderByNameAsc()).thenReturn(definitions);
        when(repository.findByTechnicalName(anyString())).thenAnswer(call -> definitions.stream()
                .filter(d -> d.getTechnicalName().equals(call.getArgument(0))).findFirst());
        return new ToolRegistry(List.of(handlers), repository, MAPPER);
    }

    public static ToolExecutor executor(ToolRegistry registry) {
        return new ToolExecutor(registry, new ArgumentValidator(), MAPPER);
    }

    public static ToolHandler handler(String name, java.util.function.Function<tools.jackson.databind.JsonNode, tools.jackson.databind.JsonNode> body) {
        return new ToolHandler() {
            @Override
            public String toolName() {
                return name;
            }

            @Override
            public tools.jackson.databind.JsonNode execute(tools.jackson.databind.JsonNode arguments) {
                return body.apply(arguments);
            }
        };
    }

    public static Optional<ToolDefinition> none() {
        return Optional.empty();
    }
}
