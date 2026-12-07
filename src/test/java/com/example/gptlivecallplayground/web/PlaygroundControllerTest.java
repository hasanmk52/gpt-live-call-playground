package com.example.gptlivecallplayground.web;

import com.example.gptlivecallplayground.agent.AgentCallService;
import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.config.SecurityConfig;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.live.JdbcEventLog;
import com.example.gptlivecallplayground.live.LiveApiException;
import com.example.gptlivecallplayground.live.LiveSessionClient;
import com.example.gptlivecallplayground.live.LiveSessionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.NoSuchElementException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PlaygroundController.class)
@Import(SecurityConfig.class)
@WithMockUser
class PlaygroundControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean AgentCallService agents;
    @MockitoBean SampleCustomerRepository customers;
    @MockitoBean LiveSessionService sessions;
    @MockitoBean LiveSessionClient client;
    @MockitoBean JdbcEventLog eventLog;
    @MockitoBean OpenAiProperties properties;

    @Test
    void returnsSdpAnswerAndSessionIdAndNeverTheApiKey() throws Exception {
        when(sessions.start(eq(1L), eq(4L), eq("v=0 offer"))).thenReturn(new LiveSessionService.StartedSession("live_1", "v=0 answer"));

        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"agentCallId\":1,\"customerId\":4,\"sdp\":\"v=0 offer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value("live_1"))
                .andExpect(jsonPath("$.sdp").value("v=0 answer"))
                .andExpect(jsonPath("$.apiKey").doesNotExist());
    }

    @Test
    void rejectsMissingSdp() throws Exception {
        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{\"agentCallId\":1,\"customerId\":4}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(sessions);
    }

    @Test
    void rejectsMissingCustomer() throws Exception {
        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{\"agentCallId\":1,\"sdp\":\"v=0\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").exists());
        verifyNoInteractions(sessions);
    }

    @Test
    void rejectsMissingAgent() throws Exception {
        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{\"customerId\":4,\"sdp\":\"v=0\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownAgentIs404() throws Exception {
        when(sessions.start(any(), any(), any())).thenThrow(new NoSuchElementException("Agent call 9 not found"));

        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{\"agentCallId\":9,\"customerId\":4,\"sdp\":\"v=0\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("Agent call 9 not found"));
    }

    @Test
    void openAiFailureIsReportedAsBadGatewayWithTheReason() throws Exception {
        when(sessions.start(any(), any(), any())).thenThrow(new LiveApiException(400, "OpenAI returned 400: model not found"));

        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{\"agentCallId\":1,\"customerId\":4,\"sdp\":\"v=0\"}"))
                .andExpect(status().isBadGateway()).andExpect(jsonPath("$.error").value("OpenAI returned 400: model not found"));
    }

    @Test
    void missingApiKeyIsReportedAsServiceUnavailable() throws Exception {
        when(sessions.start(any(), any(), any())).thenThrow(new IllegalStateException("OPENAI_API_KEY is not set."));

        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{\"agentCallId\":1,\"customerId\":4,\"sdp\":\"v=0\"}"))
                .andExpect(status().isServiceUnavailable());
    }
}
