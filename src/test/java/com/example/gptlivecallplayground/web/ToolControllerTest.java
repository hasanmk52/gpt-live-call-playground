package com.example.gptlivecallplayground.web;

import com.example.gptlivecallplayground.config.SecurityConfig;
import com.example.gptlivecallplayground.tools.ToolController;
import com.example.gptlivecallplayground.lookup.AIAgentLookupService;
import com.example.gptlivecallplayground.tools.ToolFieldException;
import com.example.gptlivecallplayground.tools.ToolService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ToolController.class)
@Import(SecurityConfig.class)
@WithMockUser
class ToolControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean ToolService service;
    @MockitoBean AIAgentLookupService lookups;

    @Test
    void lookupWhoseInputHasNoParameterIsShownOnTheLookupField() throws Exception {
        when(service.save(any())).thenThrow(new ToolFieldException("lookupId",
                "Lookup input 'region' has no tool parameter with that name"));

        mvc.perform(post("/tools").with(csrf()).param("name", "Made up").param("whatItDoes", "Does things")
                        .param("technicalName", "made_up_tool").param("lookupId", "7"))
                .andExpect(status().isOk())
                .andExpect(view().name("tools/form"))
                .andExpect(model().attributeHasFieldErrors("form", "lookupId"));
    }

    @Test
    void toolWithoutALookupCanStillBeSavedAndUserIsRedirected() throws Exception {
        mvc.perform(post("/tools").with(csrf()).param("name", "List channels").param("whatItDoes", "Lists channels")
                        .param("technicalName", "list_package_channels"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tools"));
        verify(service).save(any());
    }

    @Test
    void toolWithALookupIsSaved() throws Exception {
        mvc.perform(post("/tools").with(csrf()).param("name", "List channels").param("whatItDoes", "Lists channels")
                        .param("technicalName", "list_package_channels").param("lookupId", "7"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tools"));
        verify(service).save(argThat(form -> Long.valueOf(7).equals(form.getLookupId())));
    }

    @Test
    void invalidTechnicalNameIsRejected() throws Exception {
        mvc.perform(post("/tools").with(csrf()).param("name", "X").param("whatItDoes", "Y").param("technicalName", "Bad Name!"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "technicalName"));
    }
}
