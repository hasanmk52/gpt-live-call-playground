package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.lookup.LookupContext;
import com.example.gptlivecallplayground.tools.ToolExecutor;
import com.example.gptlivecallplayground.tools.ToolResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * Backend-owned Responses-delegation loop for ONE GPT-Live session.
 *
 * <p>Events arrive from the server-side sideband connection. Delegated Responses events are wrapped as
 * {@code {"type":"response.event","delegation_id":...,"event":{...}}}; we dispatch on {@code event.type}.
 * A function call is only acted on when the nested {@code response.output_item.done} delivers the finished item
 * (name + call_id + arguments) — never on arguments-done alone.
 *
 * <p>For every call: execute the Java tool, send {@code response.item.create(function_call_output)}. Once the
 * backend response has completed and every call it made has an output, send exactly one {@code response.create}
 * to resume the delegation. If the resumed response makes more calls the cycle repeats.
 *
 * <p>A call may run at most {@code maxToolCalls} lookups; past that the model is told {@code limit_reached} (the output
 * is still sent, so the cycle continues). Results that arrive after the session closed are dropped.
 */
public class DelegationEventProcessor {
    private static final Logger log = LoggerFactory.getLogger(DelegationEventProcessor.class);
    private static final int MAX_REMEMBERED_EVENT_IDS = 5000;

    private final String sessionId;
    private final Set<String> allowedTools;
    private final ToolExecutor executor;
    private final LookupContext context;
    private final int maxToolCalls;
    private final EventSender sender;
    private final EventLog eventLog;
    private final ToolExecutionLog executions;
    private final Executor workers;
    private final JsonMapper mapper;
    private final BiConsumer<String, Integer> onSessionClosed;

    private final Set<String> seenEventIds = Collections.synchronizedSet(new LinkedHashSet<>());
    private final Set<String> handledCalls = ConcurrentHashMap.newKeySet();
    private final Map<String, Cycle> cycles = new ConcurrentHashMap<>();
    private final AtomicInteger executedCalls = new AtomicInteger();
    private volatile boolean closed;

    /** Bookkeeping for one delegation: the calls of the current backend response and whether it finished. */
    private static final class Cycle {
        int calls;
        int pending;
        boolean completed;
    }

    public DelegationEventProcessor(String sessionId, Set<String> allowedTools, ToolExecutor executor,
                                    LookupContext context, int maxToolCalls, EventSender sender, EventLog eventLog, ToolExecutionLog executions,
                                    Executor workers, JsonMapper mapper, BiConsumer<String, Integer> onSessionClosed) {
        this.sessionId = sessionId;
        this.allowedTools = Set.copyOf(allowedTools);
        this.executor = executor;
        this.context = context;
        this.maxToolCalls = maxToolCalls;
        this.sender = sender;
        this.eventLog = eventLog;
        this.executions = executions;
        this.workers = workers;
        this.mapper = mapper;
        this.onSessionClosed = onSessionClosed;
    }

    /** Entry point for every text frame received from GPT-Live. */
    public void onMessage(String text) {
        JsonNode event;
        try {
            event = mapper.readTree(text);
        } catch (RuntimeException e) {
            eventLog.log(sessionId, EventLog.IN, EventLog.ERROR, "unparseable_frame", null, e.getMessage(), null);
            return;
        }
        String type = event.path("type").asString("");

        // Reflected raw audio is high volume and useless for debugging; audio travels on the WebRTC media track.
        if (type.equals("session.input_audio.append") || type.equals("session.output_audio.delta")) {
            return;
        }
        String eventId = event.path("event_id").asString("");
        if (!eventId.isEmpty() && isDuplicate(eventId)) {
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.OTHER, "duplicate_event_ignored", null, eventId, null);
            return;
        }

        try {
            switch (type) {
                case "response.event" -> onResponseEvent(event);
                case "session.closed" -> {
                    log.info("[{}] session.closed reason={} seconds={}", sessionId, event.path("reason").asString(""),
                            event.path("usage").path("seconds").asString(""));
                    closed = true;
                    log(event, EventLog.SESSION, type, null, "Session closed: " + event.path("reason").asString(""));
                    onSessionClosed.accept(event.path("reason").asString(""),
                            event.path("usage").path("seconds").isNumber() ? event.path("usage").path("seconds").asInt() : null);
                }
                case "error" -> {
                    String problem = event.path("error").path("code").asString("error") + ": "
                            + event.path("error").path("message").asString("");
                    log.warn("[{}] OpenAI error event: {}", sessionId, problem);
                    log(event, EventLog.ERROR, type, null, problem);
                }
                case "session.delegation.created" -> log(event, EventLog.DELEGATION, type,
                        event.path("delegation").path("id").asString(null),
                        "target=" + event.path("delegation").path("target").asString("?"));
                default -> {
                    boolean transcript = type.endsWith("_transcript.delta");
                    log(event, transcript ? EventLog.TRANSCRIPT : EventLog.SESSION, type, null,
                            transcript ? event.path("delta").asString("") : null);
                }
            }
        } catch (RuntimeException e) {
            log.error("Failed to process event {} in session {}", type, sessionId, e);
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.ERROR, "processing_failed", null,
                    type + ": " + e.getMessage(), null);
        }
    }

    private boolean isDuplicate(String eventId) {
        synchronized (seenEventIds) {
            if (!seenEventIds.add(eventId)) {
                return true;
            }
            if (seenEventIds.size() > MAX_REMEMBERED_EVENT_IDS) {
                var iterator = seenEventIds.iterator();
                iterator.next();
                iterator.remove();
            }
            return false;
        }
    }

    private void onResponseEvent(JsonNode envelope) {
        String delegationId = envelope.path("delegation_id").asString("");
        JsonNode nested = envelope.path("event");
        String nestedType = nested.path("type").asString("");

        switch (nestedType) {
            case "response.output_item.done" -> {
                JsonNode item = nested.path("item");
                if ("function_call".equals(item.path("type").asString())) {
                    log(envelope, EventLog.TOOL, "response.event → " + nestedType, delegationId,
                            "function_call " + item.path("name").asString("?") + " (" + item.path("call_id").asString("?") + ")");
                    onFunctionCall(delegationId, item);
                } else {
                    log(envelope, EventLog.DELEGATION, "response.event → " + nestedType, delegationId,
                            "item " + item.path("type").asString("?"));
                }
            }
            case "response.completed", "response.done" -> {
                log(envelope, EventLog.DELEGATION, "response.event → " + nestedType, delegationId, null);
                Cycle cycle = cycle(delegationId);
                synchronized (cycle) {
                    cycle.completed = true;
                }
                maybeContinue(delegationId);
            }
            case "response.output_text.delta", "response.function_call_arguments.delta" ->
                    log(envelope, EventLog.DELEGATION, "response.event → " + nestedType, delegationId,
                            nested.path("delta").asString(""));
            default -> log(envelope, EventLog.DELEGATION, "response.event → " + nestedType, delegationId, null);
        }
    }

    private void onFunctionCall(String delegationId, JsonNode item) {
        String callId = item.path("call_id").asString("");
        String name = item.path("name").asString("");
        String arguments = item.path("arguments").asString("");

        if (callId.isEmpty()) {
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.ERROR, "function_call_without_call_id", delegationId,
                    "Ignored a function_call item with no call_id", null);
            return;
        }
        if (!handledCalls.add(callId)) {
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.TOOL, "duplicate_call_ignored", delegationId, callId, null);
            return;
        }
        log.info("[{}] function_call received: {} call_id={} args={}", sessionId, name, callId, arguments);
        Cycle cycle = cycle(delegationId);
        synchronized (cycle) {
            cycle.calls++;
            cycle.pending++;
        }
        workers.execute(() -> runCall(delegationId, callId, name, arguments));
    }

    private void runCall(String delegationId, String callId, String name, String arguments) {
        try {
            if (!executions.begin(sessionId, callId, name, arguments)) {
                eventLog.log(sessionId, EventLog.SYSTEM, EventLog.TOOL, "duplicate_call_skipped", delegationId,
                        callId + " was already executed; not running " + name + " again", null);
                return;
            }
            long started = System.nanoTime();
            ToolResult result = executedCalls.incrementAndGet() > maxToolCalls
                    ? executor.error("limit_reached", "This call has reached its limit of " + maxToolCalls + " lookups.")
                    : executor.execute(name, arguments, allowedTools, context);
            long millis = (System.nanoTime() - started) / 1_000_000;
            executions.finish(sessionId, callId, result, millis);
            if (closed) {
                log.debug("[{}] session closed before the result of {} ({}) arrived; dropping it", sessionId, name, callId);
                return;
            }
            log.info("[{}] tool {} -> {} in {} ms: {}", sessionId, name, result.ok() ? "OK" : "ERROR(" + result.errorCode() + ")",
                    millis, abbreviate(result.outputJson(), 300));

            ObjectNode details = mapper.createObjectNode();
            details.put("call_id", callId);
            details.put("tool", name);
            details.put("arguments", arguments);
            details.put("output", result.outputJson());
            details.put("duration_ms", millis);
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.TOOL, result.ok() ? "tool.executed" : "tool.failed",
                    delegationId, name + (result.ok() ? " ok" : " failed: " + result.errorCode()) + " in " + millis + " ms",
                    details);

            ObjectNode item = mapper.createObjectNode();
            item.put("type", "function_call_output");
            item.put("call_id", callId);
            item.put("output", result.outputJson());
            ObjectNode command = mapper.createObjectNode();
            command.put("type", "response.item.create");
            command.put("event_id", "evt_" + UUID.randomUUID());
            command.set("item", item);
            send(command, delegationId, "function_call_output for " + callId);
        } catch (RuntimeException e) {
            log.error("Unexpected failure running call {} in session {}", callId, sessionId, e);
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.ERROR, "tool_dispatch_failed", delegationId,
                    callId + ": " + e.getMessage(), null);
        } finally {
            Cycle cycle = cycle(delegationId);
            synchronized (cycle) {
                cycle.pending--;
            }
            maybeContinue(delegationId);
        }
    }

    /** Sends the single {@code response.create} once the backend response finished and all its calls have outputs. */
    private void maybeContinue(String delegationId) {
        Cycle cycle = cycle(delegationId);
        synchronized (cycle) {
            if (closed || !cycle.completed || cycle.pending > 0 || cycle.calls == 0) {
                return;
            }
            cycle.completed = false;
            cycle.calls = 0;
        }
        ObjectNode command = mapper.createObjectNode();
        command.put("type", "response.create");
        command.put("event_id", "evt_" + UUID.randomUUID());
        send(command, delegationId, "resume delegated response");
    }

    private void send(ObjectNode command, String delegationId, String summary) {
        try {
            sender.send(command);
            log.info("[{}] sent {} ({})", sessionId, command.path("type").asString(), summary);
            eventLog.log(sessionId, EventLog.OUT, EventLog.DELEGATION, command.path("type").asString(), delegationId,
                    summary, command);
        } catch (Exception e) {
            log.warn("Sending {} failed in session {}", command.path("type").asString(), sessionId, e);
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.ERROR, "send_failed", delegationId,
                    command.path("type").asString() + ": " + e.getMessage(), command);
        }
    }

    private Cycle cycle(String delegationId) {
        return cycles.computeIfAbsent(delegationId, id -> new Cycle());
    }

    private void log(JsonNode event, String category, String type, String delegationId, String summary) {
        String delegation = delegationId != null ? delegationId : event.path("delegation_id").asString(null);
        eventLog.log(sessionId, EventLog.IN, category, type, delegation, summary, event);
    }

    private static String abbreviate(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max) + "…";
    }

    // exposed for tests
    Set<String> handledCallIds() {
        return new HashSet<>(handledCalls);
    }
}
