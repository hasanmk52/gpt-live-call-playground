package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.lookup.LookupContext;
import com.example.gptlivecallplayground.lookup.LookupExecutor;
import com.example.gptlivecallplayground.tools.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests the backend-owned delegation loop using event JSON shaped like the documented envelopes:
 * {"type":"response.event","delegation_id":...,"event":{...}}. Only the OpenAI connection is replaced by a recorder.
 */
class DelegationEventProcessorTest {

    /** Records everything sent to GPT-Live. */
    static class RecordingSender implements EventSender {
        final List<JsonNode> sent = new ArrayList<>();
        boolean failing;

        @Override
        public synchronized void send(JsonNode event) throws Exception {
            if (failing) throw new java.io.IOException("socket closed");
            sent.add(event);
        }

        List<String> types() {
            return sent.stream().map(e -> e.path("type").asString()).toList();
        }

        JsonNode outputFor(String callId) {
            return sent.stream().filter(e -> "response.item.create".equals(e.path("type").asString()))
                    .filter(e -> callId.equals(e.path("item").path("call_id").asString()))
                    .map(e -> MAPPER.readTree(e.path("item").path("output").asString())).findFirst().orElseThrow();
        }
    }

    static class MemoryEventLog implements EventLog {
        final List<String> entries = new ArrayList<>();

        @Override
        public void log(String sessionId, String direction, String category, String type, String delegationId, String summary, JsonNode payload) {
            entries.add(category + ":" + type);
        }
    }

    static class MemoryExecutions implements ToolExecutionLog {
        final Set<String> begun = new HashSet<>();
        final List<ToolResult> finished = new ArrayList<>();
        final Map<String, Integer> runs = new HashMap<>();

        @Override
        public boolean begin(String sessionId, String callId, String toolName, String argumentsJson) {
            boolean fresh = begun.add(sessionId + "/" + callId);
            if (fresh) runs.merge(toolName, 1, Integer::sum);
            return fresh;
        }

        @Override
        public void finish(String sessionId, String callId, ToolResult result, long durationMs) {
            finished.add(result);
        }
    }

    private RecordingSender sender;
    private MemoryEventLog eventLog;
    private MemoryExecutions executions;
    private Deque<Runnable> deferred;
    private AtomicReference<String> closedReason;
    private DelegationEventProcessor processor;
    private boolean deferWork;
    private LookupExecutor lookups;

    @BeforeEach
    void setUp() {
        sender = new RecordingSender();
        eventLog = new MemoryEventLog();
        executions = new MemoryExecutions();
        deferred = new ArrayDeque<>();
        closedReason = new AtomicReference<>();
        deferWork = false;
        lookups = mock(LookupExecutor.class);
        when(lookups.execute(any(), any(), any())).thenAnswer(call -> found(MAPPER.createObjectNode()
                .put("package", call.<JsonNode>getArgument(1).path("package_name").asString()).put("channel_count", 21)));
        processor = newProcessor(Set.of("list_package_channels"));
    }

    private DelegationEventProcessor newProcessor(Set<String> allowed) {
        return newProcessor(allowed, 20);
    }

    private DelegationEventProcessor newProcessor(Set<String> allowed, int maxToolCalls) {
        ToolRegistry registry = registry(List.of(
                definition("list_package_channels"),
                definition("check_account_balance", "{\"type\":\"object\",\"properties\":{\"package_name\":{\"type\":\"string\"}},\"required\":[\"package_name\"]}", true)));
        Executor workers = task -> { if (deferWork) deferred.add(task); else task.run(); };
        return new DelegationEventProcessor("live_1", allowed, executor(registry, lookups), new LookupContext("2", "+15550100871"),
                maxToolCalls, sender, eventLog, executions,
                workers, MAPPER, (reason, seconds) -> closedReason.set(reason));
    }

    private void runDeferred() {
        while (!deferred.isEmpty()) deferred.poll().run();
    }

    // --- frame builders -----------------------------------------------------------------------------------------
    private static String functionCall(String eventId, String delegation, String callId, String name, String arguments) {
        return """
                {"type":"response.event","event_id":"%s","delegation_id":"%s","event":{"type":"response.output_item.done",
                 "sequence_number":7,"output_index":0,"item":{"type":"function_call","call_id":"%s","name":"%s","arguments":%s}}}"""
                .formatted(eventId, delegation, callId, name, MAPPER.writeValueAsString(arguments));
    }

    private static String nested(String eventId, String delegation, String nestedType) {
        return """
                {"type":"response.event","event_id":"%s","delegation_id":"%s","event":{"type":"%s","sequence_number":9,"response":{"id":"resp_1","output":[]}}}"""
                .formatted(eventId, delegation, nestedType);
    }

    // --- tests --------------------------------------------------------------------------------------------------
    @Test
    void executesFunctionCallSendsOutputThenResumesOnceAfterCompletion() {
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Premium\"}"));
        assertThat(sender.types()).as("output sent as soon as the tool finished").containsExactly("response.item.create");

        processor.onMessage(nested("e2", "d1", "response.completed"));

        assertThat(sender.types()).containsExactly("response.item.create", "response.create");
        JsonNode item = sender.sent.getFirst().path("item");
        assertThat(item.path("type").asString()).isEqualTo("function_call_output");
        assertThat(item.path("call_id").asString()).isEqualTo("call_1");
        assertThat(sender.outputFor("call_1").path("ok").asBoolean()).isTrue();
        assertThat(sender.outputFor("call_1").path("result").path("channel_count").asInt()).isEqualTo(21);
        assertThat(executions.finished).singleElement().satisfies(r -> assertThat(r.ok()).isTrue());
    }

    @Test
    void doesNotActOnArgumentsDoneAlone() {
        processor.onMessage("""
                {"type":"response.event","event_id":"e1","delegation_id":"d1","event":{"type":"response.function_call_arguments.done",
                 "item_id":"fc_1","arguments":"{\\"package_name\\":\\"Premium\\"}"}}""");
        processor.onMessage(nested("e2", "d1", "response.completed"));

        assertThat(sender.sent).isEmpty();
        assertThat(executions.begun).isEmpty();
    }

    @Test
    void ignoresNonFunctionOutputItems() {
        processor.onMessage("""
                {"type":"response.event","event_id":"e1","delegation_id":"d1","event":{"type":"response.output_item.done","item":{"type":"message","id":"msg_1"}}}""");
        processor.onMessage(nested("e2", "d1", "response.completed"));

        assertThat(sender.sent).isEmpty();
    }

    @Test
    void parallelCallsAllGetOutputsBeforeASingleResume() {
        deferWork = true; // both calls are running when the response completes
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Basic\"}"));
        processor.onMessage(functionCall("e2", "d1", "call_2", "list_package_channels", "{\"package_name\":\"Premium\"}"));
        processor.onMessage(nested("e3", "d1", "response.completed"));
        assertThat(sender.sent).as("nothing resumed while calls are pending").isEmpty();

        runDeferred();

        assertThat(sender.types()).containsExactly("response.item.create", "response.item.create", "response.create");
        assertThat(sender.outputFor("call_1").path("result").path("package").asString()).isEqualTo("Basic");
        assertThat(sender.outputFor("call_2").path("result").path("package").asString()).isEqualTo("Premium");
    }

    @Test
    void secondCycleInTheSameDelegationResumesAgain() {
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Basic\"}"));
        processor.onMessage(nested("e2", "d1", "response.completed"));
        // resumed response asks for another tool
        processor.onMessage(functionCall("e3", "d1", "call_2", "list_package_channels", "{\"package_name\":\"Premium\"}"));
        processor.onMessage(nested("e4", "d1", "response.completed"));

        assertThat(sender.types()).containsExactly("response.item.create", "response.create", "response.item.create", "response.create");
    }

    @Test
    void completedResponseWithoutCallsDoesNotResume() {
        processor.onMessage(nested("e1", "d1", "response.completed"));

        assertThat(sender.sent).isEmpty();
    }

    @Test
    void delegationsAreTrackedIndependently() {
        deferWork = true;
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Basic\"}"));
        processor.onMessage(nested("e2", "d2", "response.completed")); // other delegation completing must not resume d1
        runDeferred();

        assertThat(sender.types()).containsExactly("response.item.create");
    }

    @Test
    void replayedEventIdIsProcessedOnce() {
        String frame = functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Premium\"}");
        processor.onMessage(frame);
        processor.onMessage(frame); // sideband replay after attach
        processor.onMessage(nested("e2", "d1", "response.completed"));

        assertThat(executions.runs.get("list_package_channels")).isEqualTo(1);
        assertThat(sender.types()).containsExactly("response.item.create", "response.create");
        assertThat(eventLog.entries).contains("OTHER:duplicate_event_ignored");
    }

    @Test
    void sameCallIdWithDifferentEventIdIsExecutedOnce() {
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Premium\"}"));
        processor.onMessage(functionCall("e9", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Premium\"}"));

        assertThat(executions.runs.get("list_package_channels")).isEqualTo(1);
        assertThat(sender.sent).hasSize(1);
        assertThat(eventLog.entries).contains("TOOL:duplicate_call_ignored");
    }

    @Test
    void callAlreadyRecordedInTheDatabaseIsNotRunOrAnsweredAgain() {
        executions.begun.add("live_1/call_1"); // e.g. executed before a backend restart
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Premium\"}"));
        processor.onMessage(nested("e2", "d1", "response.completed"));

        assertThat(executions.runs).isEmpty();
        assertThat(sender.types()).as("no duplicate output; nothing to resume with").containsExactly("response.create");
        assertThat(eventLog.entries).contains("TOOL:duplicate_call_skipped");
    }

    @Test
    void unknownToolStillAnswersWithAnErrorOutputAndResumes() {
        processor = newProcessor(Set.of("list_package_channels", "mystery"));
        processor.onMessage(functionCall("e1", "d1", "call_1", "mystery", "{}"));
        processor.onMessage(nested("e2", "d1", "response.completed"));

        JsonNode output = sender.outputFor("call_1");
        assertThat(output.path("ok").asBoolean()).isFalse();
        assertThat(output.path("error").path("code").asString()).isEqualTo("unknown_tool");
        assertThat(sender.types()).containsExactly("response.item.create", "response.create");
    }

    @Test
    void toolNotExposedToThisSessionIsRejected() {
        processor.onMessage(functionCall("e1", "d1", "call_1", "check_account_balance", "{\"package_name\":\"x\"}"));

        assertThat(sender.outputFor("call_1").path("error").path("code").asString()).isEqualTo("unknown_tool");
    }

    @Test
    void callsPastTheLimitAreAnsweredWithLimitReachedWithoutRunningAndTheCycleContinues() {
        processor = newProcessor(Set.of("list_package_channels"), 2);
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Basic\"}"));
        processor.onMessage(functionCall("e2", "d1", "call_2", "list_package_channels", "{\"package_name\":\"Basic\"}"));
        processor.onMessage(functionCall("e3", "d1", "call_3", "list_package_channels", "{\"package_name\":\"Basic\"}"));
        processor.onMessage(nested("e4", "d1", "response.completed"));

        assertThat(sender.outputFor("call_2").path("ok").asBoolean()).isTrue();
        JsonNode limited = sender.outputFor("call_3");
        assertThat(limited.path("ok").asBoolean()).isFalse();
        assertThat(limited.path("error").path("code").asString()).isEqualTo("limit_reached");
        verify(lookups, times(2)).execute(any(), any(), any());
        assertThat(sender.types()).as("the third output is still sent, then the response resumes")
                .containsExactly("response.item.create", "response.item.create", "response.item.create", "response.create");
    }

    @Test
    void aResultThatArrivesAfterTheSessionClosedIsDropped() {
        deferWork = true;
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Premium\"}"));
        processor.onMessage("{\"type\":\"session.closed\",\"event_id\":\"e2\",\"reason\":\"close_requested\"}");
        processor.onMessage(nested("e3", "d1", "response.completed"));

        runDeferred();

        assertThat(sender.sent).as("nothing is sent to a closed session").isEmpty();
    }

    @Test
    void invalidArgumentsProduceAnErrorOutput() {
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"wrong\":1}"));
        assertThat(sender.outputFor("call_1").path("error").path("code").asString()).isEqualTo("invalid_arguments");

        processor.onMessage(functionCall("e2", "d1", "call_2", "list_package_channels", "{broken"));
        assertThat(sender.outputFor("call_2").path("error").path("code").asString()).isEqualTo("invalid_arguments");
    }

    @Test
    void callWithoutCallIdIsIgnoredAndLogged() {
        processor.onMessage("""
                {"type":"response.event","event_id":"e1","delegation_id":"d1","event":{"type":"response.output_item.done",
                 "item":{"type":"function_call","name":"list_package_channels","arguments":"{}"}}}""");

        assertThat(sender.sent).isEmpty();
        assertThat(eventLog.entries).contains("ERROR:function_call_without_call_id");
    }

    @Test
    void sendFailureIsLoggedAndDoesNotBreakTheProcessor() {
        sender.failing = true;
        processor.onMessage(functionCall("e1", "d1", "call_1", "list_package_channels", "{\"package_name\":\"Premium\"}"));
        processor.onMessage(nested("e2", "d1", "response.completed"));

        assertThat(eventLog.entries).contains("ERROR:send_failed");
        sender.failing = false;
        processor.onMessage(functionCall("e3", "d1", "call_2", "list_package_channels", "{\"package_name\":\"Basic\"}"));
        assertThat(sender.types()).contains("response.item.create");
    }

    @Test
    void errorEventsAreRecordedAsErrors() {
        processor.onMessage("""
                {"type":"error","event_id":"e1","error":{"type":"invalid_request_error","code":"tool_outputs_required","message":"Missing outputs"}}""");

        assertThat(eventLog.entries).containsExactly("ERROR:error");
    }

    @Test
    void unknownEventsAndGarbageAreTolerated() {
        processor.onMessage("{\"type\":\"some.future.event\",\"event_id\":\"e1\"}");
        processor.onMessage(nested("e2", "d1", "response.something_new"));
        processor.onMessage("not json at all");

        assertThat(sender.sent).isEmpty();
        assertThat(eventLog.entries).contains("ERROR:unparseable_frame");
    }

    @Test
    void reflectedAudioIsNotLogged() {
        processor.onMessage("{\"type\":\"session.output_audio.delta\",\"delta\":\"AAAA\"}");
        processor.onMessage("{\"type\":\"session.input_audio.append\",\"audio\":\"AAAA\"}");

        assertThat(eventLog.entries).isEmpty();
    }

    @Test
    void sessionClosedNotifiesTheOwner() {
        processor.onMessage("{\"type\":\"session.closed\",\"event_id\":\"e1\",\"reason\":\"close_requested\",\"usage\":{\"seconds\":12}}");

        assertThat(closedReason.get()).isEqualTo("close_requested");
    }
}
