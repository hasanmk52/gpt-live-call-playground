package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.agent.AgentCall;
import com.example.gptlivecallplayground.agent.AgentCallService;
import com.example.gptlivecallplayground.agent.PromptAssembler;
import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.context.ResolvedCall;
import com.example.gptlivecallplayground.customer.SampleCustomer;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.lookup.AIAgentLookupProperties;
import com.example.gptlivecallplayground.lookup.LookupExecutor;
import com.example.gptlivecallplayground.tools.ToolDefinition;
import com.example.gptlivecallplayground.tools.ToolRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Verifies the session body sent to POST /v1/live/sessions (model, voice, delegation mode, tools). */
class LiveSessionConfigTest {

    private final OpenAiProperties properties = new OpenAiProperties("sk-test", "https://api.openai.com", "/v1/live/sessions",
            new OpenAiProperties.Defaults("gpt-live-1", "marin", "gpt-6-luna", "low", "auto"),
            new OpenAiProperties.Options(List.of("marin"), List.of("gpt-6-luna"), List.of("low")),
            "Backend wording from configuration.", true, true);

    private AgentCall agent(String serviceTier, String effort) {
        AgentCall agent = new AgentCall();
        agent.setName("Upgrade");
        agent.setLiveModel("gpt-live-1");
        agent.setVoice("marin");
        agent.setBackendModel("gpt-6-luna");
        agent.setReasoningEffort(effort);
        agent.setServiceTier(serviceTier);
        return agent;
    }

    private final SampleCustomer customer = new SampleCustomer("Sample", "Sample Customer", "Premium", "Active",
            LocalDate.of(2030, 1, 1), "ACC-1");

    private ResolvedCall call(List<ToolDefinition> tools) {
        return new ResolvedCall(List.of("Be brief."), List.of("Customer info for {{name}}"), List.of(), tools);
    }

    private LiveSessionService service(ToolRegistry registry) {
        return new LiveSessionService(mock(AgentCallService.class), new PromptAssembler(Clock.systemUTC(), properties), registry,
                executor(registry, mock(LookupExecutor.class)), mock(LiveSessionClient.class), properties, mock(EventLog.class),
                mock(ToolExecutionLog.class), mock(JdbcClient.class), mock(SampleCustomerRepository.class),
                new AIAgentLookupProperties(List.of("default"), List.of(), 20, 1_048_576), MAPPER);
    }

    @Test
    void buildsResponsesDelegationSessionWithBackendTools() {
        ToolDefinition exposed = definition("list_package_channels");
        ToolDefinition orphan = definitionWithoutLookup("no_lookup_tool");
        ToolRegistry registry = registry(List.of(exposed, orphan));

        JsonNode session = service(registry).buildSessionConfig(agent("auto", "low"), call(List.of(exposed, orphan)), customer, List.of(exposed, orphan));

        assertThat(session.path("model").asString()).isEqualTo("gpt-live-1");
        assertThat(session.path("instructions").asString()).contains("Be brief.");
        assertThat(session.path("audio").path("output").path("voice").asString()).isEqualTo("marin");
        assertThat(session.has("audio") && session.path("audio").has("format")).as("format must be omitted for WebRTC").isFalse();

        JsonNode delegation = session.path("delegation");
        assertThat(delegation.path("type").asString()).isEqualTo("responses");
        JsonNode responses = delegation.path("responses");
        assertThat(responses.path("model").asString()).isEqualTo("gpt-6-luna");
        assertThat(responses.path("instructions").asString()).startsWith("Backend wording from configuration.")
                .contains("## Customer info").contains("Customer info for Sample Customer");
        assertThat(responses.path("reasoning").path("effort").asString()).isEqualTo("low");
        assertThat(responses.path("tool_choice").asString()).isEqualTo("auto");
        assertThat(responses.path("parallel_tool_calls").asBoolean()).isTrue();
        assertThat(responses.has("service_tier")).as("auto tier is omitted").isFalse();
        assertThat(responses.path("tools")).hasSize(1);
        assertThat(responses.path("tools").get(0).path("name").asString()).isEqualTo("list_package_channels");
        assertThat(responses.path("tools").get(0).path("type").asString()).isEqualTo("function");
    }

    @Test
    void omitsToolSettingsWhenNoToolHasALookup() {
        ToolDefinition orphan = definitionWithoutLookup("no_lookup_tool");
        ToolRegistry registry = registry(List.of(orphan));

        JsonNode responses = service(registry).buildSessionConfig(agent("auto", ""), call(List.of(orphan)), customer, List.of(orphan)).path("delegation").path("responses");

        assertThat(responses.path("tools")).isEmpty();
        assertThat(responses.has("tool_choice")).isFalse();
        assertThat(responses.has("reasoning")).isFalse();
    }

    @Test
    void passesNonAutoServiceTier() {
        ToolRegistry registry = registry(List.of());

        JsonNode responses = service(registry).buildSessionConfig(agent("priority", "high"), call(List.of()), customer, List.of()).path("delegation").path("responses");

        assertThat(responses.path("service_tier").asString()).isEqualTo("priority");
    }

    @Test
    void clientRefusesToCallOpenAiWithoutAnApiKey() {
        OpenAiProperties noKey = new OpenAiProperties("", "https://api.openai.com", "/v1/live/sessions", properties.defaults(), properties.options(), "", true, true);
        LiveSessionClient client = new LiveSessionClient(noKey, MAPPER);

        assertThatThrownBy(() -> client.createWebRtcSession(MAPPER.createObjectNode(), "v=0"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("OPENAI_API_KEY");
    }

    @Test
    void attachUrlUsesTheSecureWebSocketScheme() {
        assertThat(properties.attachUrl("live_abc")).isEqualTo("wss://api.openai.com/v1/live/sessions/live_abc/attach");
    }
}
