package com.example.gptlivecallplayground.tools;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Set;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;

class ToolExecutorTest {

    private ToolExecutor executorWith(ToolHandler handler) {
        return executor(registry(List.of(definition("alpha")), handler));
    }

    private JsonNode parse(ToolResult result) {
        return MAPPER.readTree(result.outputJson());
    }

    @Test
    void runsHandlerAndWrapsResult() {
        ToolExecutor executor = executorWith(handler("alpha", args -> MAPPER.createObjectNode().put("echo", args.path("package_name").asString())));

        ToolResult result = executor.execute("alpha", "{\"package_name\":\"Premium\"}", Set.of("alpha"));

        assertThat(result.ok()).isTrue();
        assertThat(parse(result).path("ok").asBoolean()).isTrue();
        assertThat(parse(result).path("result").path("echo").asString()).isEqualTo("Premium");
    }

    @Test
    void unknownToolBecomesErrorResult() {
        ToolResult result = executorWith(handler("alpha", a -> a)).execute("nope", "{}", null);

        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo("unknown_tool");
        assertThat(parse(result).path("error").path("code").asString()).isEqualTo("unknown_tool");
    }

    @Test
    void toolOutsideTheSessionsAllowedSetIsRejectedEvenWithAHandler() {
        ToolResult result = executorWith(handler("alpha", a -> a)).execute("alpha", "{\"package_name\":\"x\"}", Set.of("other"));

        assertThat(result.errorCode()).isEqualTo("tool_not_available");
    }

    @Test
    void invalidJsonArgumentsAreReported() {
        ToolResult result = executorWith(handler("alpha", a -> a)).execute("alpha", "{not json", null);

        assertThat(result.errorCode()).isEqualTo("invalid_arguments");
    }

    @Test
    void schemaViolationsAreReportedWithoutRunningTheHandler() {
        boolean[] ran = {false};
        ToolExecutor executor = executorWith(handler("alpha", a -> { ran[0] = true; return a; }));

        ToolResult result = executor.execute("alpha", "{}", null);

        assertThat(result.errorCode()).isEqualTo("invalid_arguments");
        assertThat(parse(result).path("error").path("message").asString()).contains("package_name");
        assertThat(ran[0]).isFalse();
    }

    @Test
    void toolExceptionKeepsItsCodeAndMessage() {
        ToolExecutor executor = executorWith(handler("alpha", a -> { throw new ToolException("package_not_found", "No such package"); }));

        ToolResult result = executor.execute("alpha", "{\"package_name\":\"x\"}", null);

        assertThat(result.errorCode()).isEqualTo("package_not_found");
        assertThat(parse(result).path("error").path("message").asString()).isEqualTo("No such package");
    }

    @Test
    void unexpectedExceptionNeverEscapesAndDoesNotLeakDetails() {
        ToolExecutor executor = executorWith(handler("alpha", a -> { throw new IllegalStateException("db password is hunter2"); }));

        ToolResult result = executor.execute("alpha", "{\"package_name\":\"x\"}", null);

        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo("tool_failed");
        assertThat(result.outputJson()).doesNotContain("hunter2");
    }

    @Test
    void emptyArgumentsAreTreatedAsEmptyObject() {
        ToolExecutor executor = executor(registry(List.of(definition("alpha", "{\"type\":\"object\",\"properties\":{}}", true)),
                handler("alpha", a -> MAPPER.createObjectNode().put("ok", 1))));

        assertThat(executor.execute("alpha", "", null).ok()).isTrue();
    }
}
