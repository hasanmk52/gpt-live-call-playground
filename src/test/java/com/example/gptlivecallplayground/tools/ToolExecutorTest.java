package com.example.gptlivecallplayground.tools;

import com.example.gptlivecallplayground.lookup.LookupContext;
import com.example.gptlivecallplayground.lookup.LookupExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Set;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ToolExecutorTest {
    private static final LookupContext CONTEXT = new LookupContext("2", "+15550100871");

    private LookupExecutor lookups;

    @BeforeEach
    void setUp() {
        lookups = mock(LookupExecutor.class);
    }

    private ToolExecutor executorWith(ToolDefinition... definitions) {
        return executor(registry(List.of(definitions)), lookups);
    }

    private JsonNode parse(ToolResult result) {
        return MAPPER.readTree(result.outputJson());
    }

    @Test
    void runsTheToolsLookupWithTheCallContextAndReturnsItsResult() {
        when(lookups.execute(eq(LOOKUP_ID), any(), eq(CONTEXT)))
                .thenAnswer(call -> found(MAPPER.createObjectNode().put("echo", call.<JsonNode>getArgument(1).path("package_name").asString())));

        ToolResult result = executorWith(definition("alpha")).execute("alpha", "{\"package_name\":\"Premium\"}", Set.of("alpha"), CONTEXT);

        assertThat(result.ok()).isTrue();
        assertThat(result.lookupId()).isEqualTo(LOOKUP_ID);
        assertThat(parse(result).path("found").asBoolean()).isTrue();
        assertThat(parse(result).path("result").path("echo").asString()).isEqualTo("Premium");
    }

    @Test
    void aLookupErrorKeepsItsCode() {
        ObjectNode timeout = MAPPER.createObjectNode().put("ok", false);
        timeout.putObject("error").put("code", "timeout").put("message", "The lookup did not answer within 3000 ms");
        when(lookups.execute(eq(LOOKUP_ID), any(), any())).thenReturn(timeout);

        ToolResult result = executorWith(definition("alpha")).execute("alpha", "{\"package_name\":\"x\"}", null, CONTEXT);

        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo("timeout");
        assertThat(parse(result).path("error").path("message").asString()).isEqualTo("The lookup did not answer within 3000 ms");
    }

    @Test
    void unknownToolBecomesErrorResult() {
        ToolResult result = executorWith(definition("alpha")).execute("nope", "{}", null, CONTEXT);

        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo("unknown_tool");
        assertThat(parse(result).path("error").path("code").asString()).isEqualTo("unknown_tool");
    }

    @Test
    void toolOutsideTheSessionsAllowedSetIsUnknown() {
        ToolResult result = executorWith(definition("alpha")).execute("alpha", "{\"package_name\":\"x\"}", Set.of("other"), CONTEXT);

        assertThat(result.errorCode()).isEqualTo("unknown_tool");
        verify(lookups, never()).execute(any(), any(), any());
    }

    @Test
    void toolWithoutALookupIsUnavailable() {
        ToolResult result = executorWith(definitionWithoutLookup("alpha")).execute("alpha", "{\"package_name\":\"x\"}", null, CONTEXT);

        assertThat(result.errorCode()).isEqualTo("lookup_unavailable");
        verify(lookups, never()).execute(any(), any(), any());
    }

    @Test
    void disabledToolIsUnknown() {
        ToolResult result = executorWith(definition("alpha", PACKAGE_SCHEMA, false)).execute("alpha", "{\"package_name\":\"x\"}", null, CONTEXT);

        assertThat(result.errorCode()).isEqualTo("unknown_tool");
    }

    @Test
    void invalidJsonArgumentsAreReported() {
        ToolResult result = executorWith(definition("alpha")).execute("alpha", "{not json", null, CONTEXT);

        assertThat(result.errorCode()).isEqualTo("invalid_arguments");
    }

    @Test
    void schemaViolationsAreReportedWithoutRunningTheLookup() {
        ToolResult result = executorWith(definition("alpha")).execute("alpha", "{}", null, CONTEXT);

        assertThat(result.errorCode()).isEqualTo("invalid_arguments");
        assertThat(parse(result).path("error").path("message").asString()).contains("package_name");
        verify(lookups, never()).execute(any(), any(), any());
    }

    @Test
    void unexpectedExceptionNeverEscapesAndDoesNotLeakDetails() {
        when(lookups.execute(any(), any(), any())).thenThrow(new IllegalStateException("db password is hunter2"));

        ToolResult result = executorWith(definition("alpha")).execute("alpha", "{\"package_name\":\"x\"}", null, CONTEXT);

        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo("upstream_error");
        assertThat(result.outputJson()).doesNotContain("hunter2");
    }

    @Test
    void emptyArgumentsAreTreatedAsEmptyObject() {
        when(lookups.execute(any(), any(), any())).thenReturn(found(MAPPER.createObjectNode().put("n", 1)));

        ToolResult result = executorWith(definition("alpha", "{\"type\":\"object\",\"properties\":{}}", true)).execute("alpha", "", null, CONTEXT);

        assertThat(result.ok()).isTrue();
    }
}
