package com.example.gptlivecallplayground.web;

import com.example.gptlivecallplayground.config.SecurityConfig;
import com.example.gptlivecallplayground.tools.ToolController;
import com.example.gptlivecallplayground.tools.ToolRegistry;
import com.example.gptlivecallplayground.tools.ToolService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
    @MockitoBean ToolRegistry registry;

    @Test
    void newToolMustUseAnExistingJavaHandler() throws Exception {
        when(registry.hasHandler("made_up_tool")).thenReturn(false);
        when(registry.handlerNames()).thenReturn(Set.of());

        mvc.perform(post("/tools").with(csrf()).param("name", "Made up").param("whatItDoes", "Does things")
                        .param("technicalName", "made_up_tool"))
                .andExpect(status().isOk())
                .andExpect(view().name("tools/form"))
                .andExpect(model().attributeHasFieldErrors("form", "technicalName"));
        verify(service, never()).save(any());
    }

    @Test
    void toolForAnExistingHandlerIsSavedAndUserIsRedirected() throws Exception {
        when(registry.hasHandler("list_package_channels")).thenReturn(true);

        mvc.perform(post("/tools").with(csrf()).param("name", "List channels").param("whatItDoes", "Lists channels")
                        .param("technicalName", "list_package_channels"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tools"));
        verify(service).save(any());
    }

    @Test
    void invalidTechnicalNameIsRejected() throws Exception {
        mvc.perform(post("/tools").with(csrf()).param("name", "X").param("whatItDoes", "Y").param("technicalName", "Bad Name!"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "technicalName"));
    }
}
