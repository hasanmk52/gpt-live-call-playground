package com.example.gptlivecallplayground.tools;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ToolRegistryTest {
    private final ToolHandler alpha = handler("alpha", a -> MAPPER.createObjectNode());
    private final ToolHandler beta = handler("beta", a -> MAPPER.createObjectNode());

    @Test
    void exposesOnlyEnabledDefinitionsThatHaveAHandler() {
        ToolDefinition withHandler = definition("alpha");
        ToolDefinition disabled = definition("beta", PACKAGE_SCHEMA, false);
        ToolDefinition noHandler = definition("gamma");
        ToolRegistry registry = registry(List.of(withHandler, disabled, noHandler), alpha, beta);

        assertThat(registry.exposedTools()).containsExactly(withHandler);
        assertThat(registry.isExposed(noHandler)).isFalse();
        assertThat(registry.isExposed(disabled)).isFalse();
    }

    @Test
    void resolveReturnsEmptyForUnknownDisabledOrHandlerlessTools() {
        ToolRegistry registry = registry(List.of(definition("alpha"), definition("beta", PACKAGE_SCHEMA, false), definition("gamma")), alpha, beta);

        assertThat(registry.resolve("alpha")).isPresent();
        assertThat(registry.resolve("beta")).as("disabled").isEmpty();
        assertThat(registry.resolve("gamma")).as("no handler").isEmpty();
        assertThat(registry.resolve("missing")).isEmpty();
    }

    @Test
    void rejectsDuplicateHandlers() {
        assertThatThrownBy(() -> registry(List.of(), alpha, handler("alpha", a -> a)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Duplicate tool handler");
    }

    @Test
    void buildsResponsesFunctionToolsAndDropsToolsWithoutHandler() {
        ToolDefinition alphaDef = definition("alpha");
        ToolDefinition orphan = definition("gamma");
        ToolRegistry registry = registry(List.of(alphaDef, orphan), alpha);

        List<ObjectNode> tools = registry.responsesTools(List.of(alphaDef, orphan));

        assertThat(tools).hasSize(1);
        JsonNode tool = tools.getFirst();
        assertThat(tool.path("type").asString()).isEqualTo("function");
        assertThat(tool.path("name").asString()).isEqualTo("alpha");
        assertThat(tool.path("description").asString()).contains("Does alpha.").contains("Use it when:");
        assertThat(tool.path("parameters").path("required").get(0).asString()).isEqualTo("package_name");
    }
}
