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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PlaygroundController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {"app.security.enabled=true", "app.security.username=tester", "app.security.password=s3cret"})
class SecurityConfigTest {
    @Autowired MockMvc mvc;
    @MockitoBean AgentCallService agents;
    @MockitoBean SampleCustomerRepository customers;
    @MockitoBean LiveSessionService sessions;
    @MockitoBean LiveSessionClient client;
    @MockitoBean JdbcEventLog eventLog;
    @MockitoBean OpenAiProperties properties;

    @Test
    void pagesRequireALogin() throws Exception {
        mvc.perform(get("/playground")).andExpect(status().isUnauthorized());
    }

    @Test
    void apiRequiresALogin() throws Exception {
        mvc.perform(post("/api/live/sessions").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(get("/playground").with(httpBasic("tester", "nope"))).andExpect(status().isUnauthorized());
    }

    @Test
    void correctCredentialsAreAcceptedAndApiCallsNeedNoCsrfToken() throws Exception {
        // reaches the controller (400 = our own validation of the empty body), not a 401/403 from security
        mvc.perform(post("/api/live/sessions").with(httpBasic("tester", "s3cret"))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }
}
