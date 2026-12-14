package com.example.gptlivecallplayground.lookup;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** The rendered screens must never contain a secret header value, even when a save fails and the form is shown again. */
@SpringBootTest
@AutoConfigureMockMvc
class AIAgentLookupScreenTest {
    @Autowired MockMvc mvc;
    @Autowired AIAgentLookupRepository repository;

    private Long billingId() {
        return repository.findByNameIgnoreCase("Account balance (billing API)").orElseThrow().getId();
    }

    @Test
    void editScreenShowsNoSecretValueButSaysOneIsSet() throws Exception {
        String html = mvc.perform(get("/lookups/" + billingId())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).doesNotContain("demo-billing-token").doesNotContain("Bearer");
        assertThat(html).contains("Value set. Leave empty to keep the stored value.").contains("••••••");
        // the non-secret header is shown as it is
        assertThat(html).contains("application/json");
    }

    @Test
    void listScreenShowsTheLookupsAndWhoUsesThem() throws Exception {
        String html = mvc.perform(get("/lookups")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Account balance (billing API)", "Package channels", "Check account balance");
        assertThat(html).doesNotContain("demo-billing-token");
    }

    @Test
    void failedSaveShowsTheErrorAndDoesNotEchoTheTypedSecret() throws Exception {
        String html = mvc.perform(post("/lookups").with(csrf())
                        .param("id", String.valueOf(billingId()))
                        .param("name", "Account balance (billing API)")
                        .param("type", "URL_GET")
                        .param("urlTemplate", "http://{host}/balance")
                        .param("timeoutMs", "3000")
                        .param("headers[0].name", "Authorization").param("headers[0].value", "typed-secret-xyz")
                        .param("headers[0].secret", "true")
                        .param("outputs[0].name", "balance").param("outputs[0].path", "$.data.balance.amount"))
                .andExpect(status().isOk()).andExpect(view().name("lookups/form"))
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Placeholders are only allowed in the path and query of the URL");
        assertThat(html).doesNotContain("typed-secret-xyz");
        // nothing was saved
        assertThat(repository.findById(billingId()).orElseThrow().getUrlTemplate()).contains("{account_number}");
    }
}
