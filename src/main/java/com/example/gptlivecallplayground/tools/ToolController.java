package com.example.gptlivecallplayground.tools;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** "Backend tools" screens. A tool only becomes usable when a {@link ToolHandler} with the same technical name exists. */
@Controller
public class ToolController {
    private final ToolService service;
    private final ToolRegistry registry;

    public ToolController(ToolService service, ToolRegistry registry) {
        this.service = service;
        this.registry = registry;
    }

    @GetMapping("/tools")
    String list(Model model) {
        model.addAttribute("tools", service.list());
        model.addAttribute("handlerNames", registry.handlerNames());
        model.addAttribute("active", "tools");
        return "tools/list";
    }

    @GetMapping("/tools/new")
    String create(Model model) {
        ToolForm form = new ToolForm();
        form.getParameters().add(new ToolForm.Param());
        return form(model, form, null);
    }

    @GetMapping("/tools/{id}")
    String edit(@PathVariable Long id, Model model) {
        return form(model, service.toForm(id), id);
    }

    @PostMapping("/tools")
    String save(@Valid @ModelAttribute("form") ToolForm form, BindingResult result, Model model,
                RedirectAttributes redirect) {
        if (form.getId() == null && form.getTechnicalName() != null && !registry.hasHandler(form.getTechnicalName())) {
            result.rejectValue("technicalName", "no.handler",
                    "There is no Java handler named '" + form.getTechnicalName() + "'. Add a ToolHandler first.");
        }
        if (!result.hasErrors()) {
            try {
                service.save(form);
                redirect.addFlashAttribute("flash", "Saved \"" + form.getName() + "\"");
                return "redirect:/tools";
            } catch (IllegalArgumentException e) {
                result.rejectValue("technicalName", "duplicate", e.getMessage());
            }
        }
        return form(model, form, form.getId());
    }

    @PostMapping("/tools/{id}/delete")
    String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            service.delete(id);
            redirect.addFlashAttribute("flash", "Tool deleted");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("flashError", e.getMessage());
        }
        return "redirect:/tools";
    }

    private String form(Model model, ToolForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("existing", id != null);
        model.addAttribute("usedIn", id == null ? java.util.List.of() : service.usedIn(id));
        // Only handlers that exist in the backend and do not have a definition yet can be picked for a new tool.
        java.util.Set<String> defined = service.list().stream().map(ToolDefinition::getTechnicalName)
                .collect(java.util.stream.Collectors.toSet());
        model.addAttribute("availableHandlers", registry.handlerNames().stream()
                .filter(name -> !defined.contains(name)).sorted().toList());
        model.addAttribute("active", "tools");
        return "tools/form";
    }
}
