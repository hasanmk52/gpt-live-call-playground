package com.example.gptlivecallplayground.context;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/** "AI Agent Call Context" screens: a reusable bundle of ordered System / Customer info / FAQ sections and backend tools. */
@Controller
public class CallContextController {
    private final CallContextService service;
    private final SystemContextService systems;
    private final CustomerInfoContextService infos;
    private final FaqContextService faqs;
    private final JsonMapper mapper;

    public CallContextController(CallContextService service, SystemContextService systems,
                                 CustomerInfoContextService infos, FaqContextService faqs, JsonMapper mapper) {
        this.service = service;
        this.systems = systems;
        this.infos = infos;
        this.faqs = faqs;
        this.mapper = mapper;
    }

    @GetMapping("/call-contexts")
    String list(Model model) {
        model.addAttribute("rows", service.rows());
        model.addAttribute("listTitle", "AI Agent Call contexts");
        model.addAttribute("crumb", "AI Agent Call Context");
        model.addAttribute("lead", "A reusable bundle of context sections and tools. Pick it in any AI Agent Call.");
        model.addAttribute("basePath", "/call-contexts");
        model.addAttribute("newLabel", "New call context");
        model.addAttribute("detailLabel", "Contains");
        model.addAttribute("active", "callcontexts");
        return "contexts/list";
    }

    @GetMapping("/call-contexts/new")
    String create(Model model) {
        return form(model, new CallContextForm(), null);
    }

    @GetMapping("/call-contexts/{id}")
    String edit(@PathVariable Long id, Model model) {
        return form(model, service.toForm(id), id);
    }

    @PostMapping("/call-contexts")
    String save(@Valid @ModelAttribute("form") CallContextForm form, BindingResult result, Model model,
                RedirectAttributes redirect) {
        if (nullToEmpty(form.getSystemIds()).isEmpty() && nullToEmpty(form.getCustomerInfoIds()).isEmpty()
                && nullToEmpty(form.getFaqIds()).isEmpty()) {
            result.reject("sections.empty", "Pick at least one section across the three lists");
        }
        if (result.hasErrors()) {
            return form(model, form, form.getId());
        }
        redirect.addFlashAttribute("flash", "Saved \"" + service.save(form).getName() + "\"");
        return "redirect:/call-contexts";
    }

    @PostMapping("/call-contexts/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            service.delete(id);
            redirect.addFlashAttribute("flash", "Call context deleted");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:/call-contexts";
    }

    private String form(Model model, CallContextForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("usedIn", id == null ? List.of() : service.usedIn(id));
        model.addAttribute("systemOptionsJson", mapper.writeValueAsString(systems.options()));
        model.addAttribute("customerInfoOptionsJson", mapper.writeValueAsString(infos.options()));
        model.addAttribute("faqOptionsJson", mapper.writeValueAsString(faqs.options()));
        model.addAttribute("toolOptionsJson", mapper.writeValueAsString(service.allTools().stream()
                .map(t -> new ContextOption(t.getId(), t.getName(), t.getToolType().label())).toList()));
        model.addAttribute("active", "callcontexts");
        return "contexts/call-context-form";
    }

    private static List<Long> nullToEmpty(List<Long> ids) {
        return ids == null ? List.of() : ids;
    }
}
