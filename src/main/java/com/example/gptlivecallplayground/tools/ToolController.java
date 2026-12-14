package com.example.gptlivecallplayground.tools;

import com.example.gptlivecallplayground.lookup.AIAgentLookup;
import com.example.gptlivecallplayground.lookup.AIAgentLookupService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The AI Agent Call Tools screens: what the agent may ask our backend to do, and which lookup answers it. */
@Controller
public class ToolController {
    private final ToolService service;
    private final AIAgentLookupService lookups;
    private final JsonMapper mapper;

    public ToolController(ToolService service, AIAgentLookupService lookups, JsonMapper mapper) {
        this.service = service;
        this.lookups = lookups;
        this.mapper = mapper;
    }

    @GetMapping("/tools")
    String list(Model model) {
        model.addAttribute("tools", service.list());
        model.addAttribute("lookupNames", lookups.list().stream()
                .collect(Collectors.toMap(AIAgentLookup::getId, AIAgentLookup::getName)));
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
    String save(@Valid @ModelAttribute("form") ToolForm form, BindingResult result, Model model, RedirectAttributes redirect) {
        if (!result.hasErrors()) {
            try {
                service.save(form);
                redirect.addFlashAttribute("flash", "Saved \"" + form.getName() + "\"");
                return "redirect:/tools";
            } catch (IllegalArgumentException e) {
                result.rejectValue("technicalName", "duplicate", e.getMessage());
            } catch (ToolFieldException e) {
                result.rejectValue(e.field(), "tool.invalid", e.getMessage());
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
        model.addAttribute("usedIn", id == null ? List.of() : service.usedIn(id));
        model.addAttribute("lookups", lookups.list());
        model.addAttribute("lookupInputsJson", lookupInputsJson());
        model.addAttribute("active", "tools");
        return "tools/form";
    }

    /** Every lookup's inputs, so the screen can show what the selected lookup needs without a round trip. */
    private String lookupInputsJson() {
        Map<Long, Object> byId = new LinkedHashMap<>();
        lookups.inputsById().forEach((lookupId, inputs) -> {
            ArrayNode array = mapper.createArrayNode();
            inputs.forEach(input -> {
                ObjectNode node = array.addObject();
                node.put("name", input.name());
                node.put("context", input.context());
            });
            byId.put(lookupId, array);
        });
        return mapper.writeValueAsString(byId);
    }
}
