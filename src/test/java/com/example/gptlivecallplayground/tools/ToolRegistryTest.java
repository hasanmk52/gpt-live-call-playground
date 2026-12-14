package com.example.gptlivecallplayground.tools;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;

class ToolRegistryTest {

    @Test
    void exposesOnlyEnabledDefinitionsThatHaveALookup() {
        ToolDefinition withLookup = definition("alpha");
        ToolDefinition disabled = definition("beta", PACKAGE_SCHEMA, false);
        ToolDefinition noLookup = definitionWithoutLookup("gamma");
        ToolRegistry registry = registry(List.of(withLookup, disabled, noLookup));

        assertThat(registry.exposedTools()).containsExactly(withLookup);
        assertThat(registry.isExposed(noLookup)).isFalse();
        assertThat(registry.isExposed(disabled)).isFalse();
    }

    @Test
    void resolveReturnsEmptyForUnknownOrDisabledToolsAndCarriesTheLookupId() {
        ToolRegistry registry = registry(List.of(definition("alpha"), definition("beta", PACKAGE_SCHEMA, false), definitionWithoutLookup("gamma")));

        assertThat(registry.resolve("alpha")).get().extracting(ResolvedTool::lookupId).isEqualTo(LOOKUP_ID);
        assertThat(registry.resolve("beta")).as("disabled").isEmpty();
        assertThat(registry.resolve("gamma")).as("enabled, but no lookup").get().extracting(ResolvedTool::lookupId).isNull();
        assertThat(registry.resolve("missing")).isEmpty();
    }

    @Test
    void buildsResponsesFunctionToolsAndDropsToolsWithoutALookup() {
        ToolDefinition alphaDef = definition("alpha");
        ToolDefinition orphan = definitionWithoutLookup("gamma");
        ToolRegistry registry = registry(List.of(alphaDef, orphan));

        List<ObjectNode> tools = registry.responsesTools(List.of(alphaDef, orphan));

        assertThat(tools).hasSize(1);
        JsonNode tool = tools.getFirst();
        assertThat(tool.path("type").asString()).isEqualTo("function");
        assertThat(tool.path("name").asString()).isEqualTo("alpha");
        assertThat(tool.path("description").asString()).contains("Does alpha.").contains("Use it when:");
        assertThat(tool.path("parameters").path("required").get(0).asString()).isEqualTo("package_name");
    }
}
