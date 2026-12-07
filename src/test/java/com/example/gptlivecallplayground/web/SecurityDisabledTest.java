package com.example.gptlivecallplayground.web;

import com.example.gptlivecallplayground.agent.AgentCallService;
import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.config.SecurityConfig;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.live.JdbcEventLog;
import com.example.gptlivecallplayground.live.LiveSessionClient;
import com.example.gptlivecallplayground.live.LiveSessionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Default configuration: no login required (APP_AUTH_ENABLED is not set). */
@WebMvcTest(PlaygroundController.class)
@Import(SecurityConfig.class)
class SecurityDisabledTest {
    @Autowired MockMvc mvc;
    @MockitoBean AgentCallService agents;
    @MockitoBean SampleCustomerRepository customers;
    @MockitoBean LiveSessionService sessions;
    @MockitoBean LiveSessionClient client;
    @MockitoBean JdbcEventLog eventLog;
    @MockitoBean OpenAiProperties properties;

    @Test
    void apiIsReachableWithoutALogin() throws Exception {
        // 400 = our own body validation, i.e. the request got past security
        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }
}
