package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.agent.AgentCall;
import com.example.gptlivecallplayground.agent.AgentCallService;
import com.example.gptlivecallplayground.agent.ResolvedAgent;
import com.example.gptlivecallplayground.agent.PromptAssembler;
import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.context.ResolvedCall;
import com.example.gptlivecallplayground.customer.SampleCustomer;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.tools.ToolDefinition;
import com.example.gptlivecallplayground.lookup.AIAgentLookupProperties;
import com.example.gptlivecallplayground.lookup.LookupContext;
import com.example.gptlivecallplayground.tools.ToolExecutor;
import com.example.gptlivecallplayground.tools.ToolRegistry;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * GPT-Live session management: builds the session from an agent configuration, creates it with the server-side API key,
 * attaches the backend sideband (which owns tool execution) and returns the SDP answer for the browser.
 */
@Service
public class LiveSessionService {
    private static final Logger log = LoggerFactory.getLogger(LiveSessionService.class);
    /** Separate logger so the (long, customer-specific) prompts can be switched on alone: logging.level.gptlive.prompts=DEBUG */
    private static final Logger promptLog = LoggerFactory.getLogger("gptlive.prompts");

    private record ActiveSession(String id, SidebandConnection sideband, CompletableFuture<Void> closed) {
    }

    private final AgentCallService agents;
    private final PromptAssembler prompts;
    private final ToolRegistry registry;
    private final ToolExecutor executor;
    private final AIAgentLookupProperties lookupProperties;
    private final LiveSessionClient client;
    private final OpenAiProperties properties;
    private final EventLog eventLog;
    private final ToolExecutionLog executions;
    private final JdbcClient jdbc;
    private final SampleCustomerRepository customers;
    private final JsonMapper mapper;
    private final Executor workers = Executors.newVirtualThreadPerTaskExecutor();
    private final Map<String, ActiveSession> active = new ConcurrentHashMap<>();

    public LiveSessionService(AgentCallService agents, PromptAssembler prompts, ToolRegistry registry,
                              ToolExecutor executor, LiveSessionClient client, OpenAiProperties properties,
                              EventLog eventLog, ToolExecutionLog executions, JdbcClient jdbc,
                              SampleCustomerRepository customers, AIAgentLookupProperties lookupProperties, JsonMapper mapper) {
        this.agents = agents;
        this.prompts = prompts;
        this.registry = registry;
        this.executor = executor;
        this.client = client;
        this.properties = properties;
        this.eventLog = eventLog;
        this.executions = executions;
        this.jdbc = jdbc;
        this.customers = customers;
        this.lookupProperties = lookupProperties;
        this.mapper = mapper;
    }

    public record StartedSession(String sessionId, String sdpAnswer) {
    }

    public StartedSession start(Long agentCallId, Long customerId, String sdpOffer) {
        ResolvedAgent resolved = agents.resolve(agentCallId);
        AgentCall agent = resolved.agent();
        SampleCustomer customer = customers.findById(customerId)
                .orElseThrow(() -> new NoSuchElementException("Customer " + customerId + " not found"));
        List<ToolDefinition> exposed = resolved.call().tools().stream().filter(registry::isExposed).toList();
        Set<String> toolNames = exposed.stream().map(ToolDefinition::getTechnicalName).collect(Collectors.toSet());

        ObjectNode sessionConfig = buildSessionConfig(agent, resolved.call(), customer, exposed);
        LiveSessionClient.CreatedSession created = client.createWebRtcSession(sessionConfig, sdpOffer);
        String sessionId = created.sessionId();

        log.info("[{}] session created for agent '{}' as customer '{}' (voice={}, backend model={}, reasoning={}) with tools {}", sessionId,
                agent.getName(), customer.getName(), agent.getVoice(), agent.getBackendModel(), agent.getReasoningEffort(), toolNames);
        if (promptLog.isDebugEnabled()) {
            JsonNode responses = sessionConfig.path("delegation").path("responses");
            promptLog.debug("[{}] voice instructions sent to GPT-Live (voice={}):\n{}", sessionId,
                    sessionConfig.path("audio").path("output").path("voice").asString(""),
                    sessionConfig.path("instructions").asString(""));
            promptLog.debug("[{}] backend instructions sent in delegation.responses (model={}, reasoning={}):\n{}", sessionId,
                    responses.path("model").asString(""), responses.path("reasoning").path("effort").asString("-"),
                    responses.path("instructions").asString(""));
            promptLog.debug("[{}] backend tools sent in delegation.responses: {}", sessionId, responses.path("tools"));
        }
        jdbc.sql("INSERT INTO live_session (id, agent_call_id) VALUES (:id, :agent)")
                .param("id", sessionId).param("agent", agent.getId()).update();
        eventLog.log(sessionId, EventLog.OUT, EventLog.SESSION, "POST /v1/live/sessions", null,
                "Session created for agent '" + agent.getName() + "' as customer '" + customer.getName() + "' with tools " + toolNames, sessionConfig);

        CompletableFuture<Void> closed = new CompletableFuture<>();
        // the customer picked on the Playground is who is "on the call": lookups take customerId / msisdn from here, never from the model
        LookupContext lookupContext = new LookupContext(String.valueOf(customer.getId()), customer.getMsisdn());
        DelegationEventProcessor processor = new DelegationEventProcessor(sessionId, toolNames, executor, lookupContext,
                lookupProperties.maxToolCallsPerCall(), event -> {
            ActiveSession session = active.get(sessionId);
            if (session == null) {
                throw new IllegalStateException("session " + sessionId + " is not connected");
            }
            session.sideband().send(event);
        }, eventLog, executions, workers, mapper, (reason, seconds) -> onClosed(sessionId, reason, seconds, closed));

        try {
            SidebandConnection sideband = SidebandConnection.connect(
                    URI.create(properties.attachUrl(sessionId)), properties.apiKey(), mapper,
                    processor::onMessage, why -> onSidebandGone(sessionId, why, closed));
            active.put(sessionId, new ActiveSession(sessionId, sideband, closed));
            log.info("[{}] backend sideband attached: this app now runs the tools for the session", sessionId);
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.SESSION, "sideband.attached", null,
                    "Backend sideband attached; backend executes tools for this session", null);
        } catch (Exception e) {
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.ERROR, "sideband.attach_failed", null, String.valueOf(e), null);
            throw new LiveApiException(502, "Session was created but the backend could not attach to it: " + e);
        }
        return new StartedSession(sessionId, created.sdpAnswer());
    }

    ObjectNode buildSessionConfig(AgentCall agent, ResolvedCall call, SampleCustomer customer, List<ToolDefinition> exposedTools) {
        ObjectNode session = mapper.createObjectNode();
        session.put("model", agent.getLiveModel());
        session.put("instructions", prompts.liveInstructions(call, customer));
        session.putObject("audio").putObject("output").put("voice", agent.getVoice());

        ObjectNode delegation = session.putObject("delegation");
        delegation.put("type", "responses");
        ObjectNode responses = delegation.putObject("responses");
        responses.put("model", agent.getBackendModel());
        responses.put("instructions", prompts.backendInstructions(call, customer));
        ArrayNode tools = responses.putArray("tools");
        registry.responsesTools(exposedTools).forEach(tools::add);
        if (!tools.isEmpty()) {
            responses.put("tool_choice", "auto");
            responses.put("parallel_tool_calls", true);
        }
        if (agent.getReasoningEffort() != null && !agent.getReasoningEffort().isBlank()) {
            responses.putObject("reasoning").put("effort", agent.getReasoningEffort());
        }
        if (agent.getServiceTier() != null && !agent.getServiceTier().isBlank() && !"auto".equals(agent.getServiceTier())) {
            responses.put("service_tier", agent.getServiceTier());
        }
        return session;
    }

    /** Ends the session: session.close over the sideband, wait for session.closed, then release the connection. */
    public void close(String sessionId) {
        ActiveSession session = active.get(sessionId);
        if (session == null) {
            return;
        }
        try {
            ObjectNode command = mapper.createObjectNode();
            command.put("type", "session.close");
            session.sideband().send(command);
            log.info("[{}] closing session (session.close sent)", sessionId);
            eventLog.log(sessionId, EventLog.OUT, EventLog.SESSION, "session.close", null, "Closing session", command);
            session.closed().get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.info("Session {} did not confirm close in time: {}", sessionId, e.toString());
            onClosed(sessionId, "close_unconfirmed", null, session.closed());
        }
    }

    private void onClosed(String sessionId, String reason, Integer seconds, CompletableFuture<Void> closed) {
        ActiveSession session = active.remove(sessionId);
        jdbc.sql("UPDATE live_session SET closed_at = now(), close_reason = :r, usage_seconds = :s WHERE id = :id")
                .param("r", reason).param("s", seconds).param("id", sessionId).update();
        if (session != null) {
            session.sideband().close();
        }
        closed.complete(null);
    }

    private void onSidebandGone(String sessionId, String why, CompletableFuture<Void> closed) {
        if (active.containsKey(sessionId)) {
            eventLog.log(sessionId, EventLog.SYSTEM, EventLog.SESSION, "sideband.closed", null, why, null);
            onClosed(sessionId, "sideband_closed", null, closed);
        }
    }

    @PreDestroy
    void shutdown() {
        active.keySet().forEach(this::close);
    }
}
