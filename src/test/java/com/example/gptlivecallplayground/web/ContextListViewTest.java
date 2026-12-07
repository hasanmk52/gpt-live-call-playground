package com.example.gptlivecallplayground.web;

import com.example.gptlivecallplayground.config.SecurityConfig;
import com.example.gptlivecallplayground.context.*;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.agent.PromptAssembler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Renders the four generic list screens and checks that the heading and tab title come out as text, not as markup. */
@WebMvcTest({SystemContextController.class, CustomerInfoContextController.class, FaqContextController.class, CallContextController.class})
@Import(SecurityConfig.class)
@WithMockUser
class ContextListViewTest {
    @Autowired MockMvc mvc;
    @MockitoBean SystemContextService systems;
    @MockitoBean CustomerInfoContextService infos;
    @MockitoBean FaqContextService faqs;
    @MockitoBean CallContextService callContexts;
    @MockitoBean SampleCustomerRepository customers;
    @MockitoBean PromptAssembler prompts;
    @MockitoBean JsonMapper mapper;

    private String page(String path) throws Exception {
        return mvc.perform(get(path)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void listScreensShowTheirTitleAsText() throws Exception {
        when(systems.rows()).thenReturn(List.of());
        when(infos.rows()).thenReturn(List.of());
        when(faqs.rows()).thenReturn(List.of());
        when(callContexts.rows()).thenReturn(List.of());

        assertThat(page("/system-contexts")).contains("<h1>System contexts</h1>").contains("<title>System contexts</title>");
        assertThat(page("/customer-info-contexts")).contains("<h1>Customer info contexts</h1>");
        assertThat(page("/faq-contexts")).contains("<h1>FAQ contexts</h1>").doesNotContain("th:text").doesNotContain("&lt;title");
        assertThat(page("/call-contexts")).contains("<h1>AI Agent Call contexts</h1>");
    }
}
