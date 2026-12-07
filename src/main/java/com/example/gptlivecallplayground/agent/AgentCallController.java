package com.example.gptlivecallplayground.agent;

import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.context.CallContextService;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** "AI Agent Call" screens: list, create/edit (call contexts, voice, tool-selection model) and a live "what the agent gets" preview. */
@Controller
public class AgentCallController {
    private final AgentCallService service;
    private final CallContextService callContexts;
    private final SampleCustomerRepository customers;
    private final OpenAiProperties properties;
    private final JsonMapper mapper;

    public AgentCallController(AgentCallService service, CallContextService callContexts,
                               SampleCustomerRepository customers, OpenAiProperties properties, JsonMapper mapper) {
        this.service = service;
        this.callContexts = callContexts;
        this.customers = customers;
        this.properties = properties;
        this.mapper = mapper;
    }

    @GetMapping("/agents")
    String list(Model model) {
        model.addAttribute("agents", service.summaries());
        model.addAttribute("active", "agents");
        return "agents/list";
    }

    @GetMapping("/agents/new")
    String create(Model model) {
        return form(model, service.newForm());
    }

    @GetMapping("/agents/{id}")
    String edit(@PathVariable Long id, Model model) {
        return form(model, service.toForm(id));
    }

    @PostMapping("/agents")
    String save(@Valid @ModelAttribute("form") AgentForm form, BindingResult result, Model model,
                RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return form(model, form);
        }
        AgentCall saved = service.save(form);
        redirect.addFlashAttribute("flash", "Saved \"" + saved.getName() + "\"");
        return "redirect:/agents";
    }

    @PostMapping("/agents/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirect) {
        service.delete(id);
        redirect.addFlashAttribute("flash", "AI agent call deleted");
        return "redirect:/agents";
    }

    /** Rendered into the right-hand "What the agent gets" panel as the user changes the picked call contexts. */
    @PostMapping("/api/agents/preview")
    @ResponseBody
    Map<String, Object> preview(@RequestParam(required = false) List<Long> callContextIds,
                                @RequestParam(required = false) Long customerId) {
        return service.preview(callContextIds, customerId);
    }

    private String form(Model model, AgentForm form) {
        model.addAttribute("form", form);
        model.addAttribute("customers", customers.findAll());
        model.addAttribute("contextOptionsJson", mapper.writeValueAsString(callContexts.options()));
        model.addAttribute("voices", withCurrent(properties.options().voices(), form.getVoice()));
        model.addAttribute("backendModels", withCurrent(properties.options().backendModels(), form.getBackendModel()));
        model.addAttribute("efforts", withCurrent(properties.options().reasoningEfforts(), form.getReasoningEffort()));
        model.addAttribute("active", "agents");
        return "agents/form";
    }

    /** Keeps an already saved value selectable even if the backend list no longer contains it. */
    private static List<String> withCurrent(List<String> options, String current) {
        if (current == null || current.isBlank() || options.contains(current)) {
            return options;
        }
        List<String> all = new ArrayList<>(options);
        all.add(current);
        return all;
    }
}
