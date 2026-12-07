package com.example.gptlivecallplayground.context;

import com.example.gptlivecallplayground.agent.AgentCallRepository;
import com.example.gptlivecallplayground.tools.ToolDefinition;
import com.example.gptlivecallplayground.tools.ToolDefinitionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class CallContextService {
    private final CallContextRepository repository;
    private final SystemContextRepository systems;
    private final CustomerInfoContextRepository infos;
    private final FaqContextRepository faqs;
    private final ToolDefinitionRepository tools;
    private final AgentCallRepository agents;

    public CallContextService(CallContextRepository repository, SystemContextRepository systems,
                              CustomerInfoContextRepository infos, FaqContextRepository faqs,
                              ToolDefinitionRepository tools, AgentCallRepository agents) {
        this.repository = repository;
        this.systems = systems;
        this.infos = infos;
        this.faqs = faqs;
        this.tools = tools;
        this.agents = agents;
    }

    @Transactional(readOnly = true)
    public List<ContextRow> rows() {
        return repository.findAllByOrderByNameAsc().stream().map(c -> new ContextRow(c.getId(), c.getName(),
                c.getDescription(), summary(c), usedIn(c.getId()).stream().map(Ref::name).toList())).toList();
    }

    @Transactional(readOnly = true)
    public List<ContextOption> options() {
        return repository.findAllByOrderByNameAsc().stream()
                .map(c -> new ContextOption(c.getId(), c.getName(), summary(c))).toList();
    }

    /** "1 system · 1 customer info · 2 FAQ · 2 tools", as in the mockup's picker. */
    static String summary(CallContext c) {
        int tools = c.getTools().size();
        return c.getSystemContexts().size() + " system · " + c.getCustomerInfoContexts().size() + " customer info · "
                + c.getFaqContexts().size() + " FAQ · " + (tools == 0 ? "no tools" : tools + (tools == 1 ? " tool" : " tools"));
    }

    @Transactional(readOnly = true)
    public CallContextForm toForm(Long id) {
        CallContext c = repository.findById(id).orElseThrow(() -> new NoSuchElementException("Call context " + id + " not found"));
        CallContextForm form = new CallContextForm();
        form.setId(c.getId());
        form.setName(c.getName());
        form.setDescription(c.getDescription());
        c.getSystemContexts().forEach(s -> form.getSystemIds().add(s.getId()));
        c.getCustomerInfoContexts().forEach(s -> form.getCustomerInfoIds().add(s.getId()));
        c.getFaqContexts().forEach(s -> form.getFaqIds().add(s.getId()));
        c.getTools().forEach(t -> form.getToolIds().add(t.getId()));
        return form;
    }

    @Transactional
    public CallContext save(CallContextForm form) {
        CallContext c = form.getId() == null ? new CallContext()
                : repository.findById(form.getId()).orElseThrow(() -> new NoSuchElementException("Call context not found"));
        c.setName(form.getName().strip());
        c.setDescription(form.getDescription() == null ? "" : form.getDescription().strip());
        replace(c.getSystemContexts(), Ordered.byIds(form.getSystemIds(), systems.findAllById(nullSafe(form.getSystemIds())), SystemContext::getId));
        replace(c.getCustomerInfoContexts(), Ordered.byIds(form.getCustomerInfoIds(), infos.findAllById(nullSafe(form.getCustomerInfoIds())), CustomerInfoContext::getId));
        replace(c.getFaqContexts(), Ordered.byIds(form.getFaqIds(), faqs.findAllById(nullSafe(form.getFaqIds())), FaqContext::getId));
        c.getTools().clear();
        c.getTools().addAll(tools.findAllById(nullSafe(form.getToolIds())));
        return repository.save(c);
    }

    private static <T> void replace(List<T> target, List<T> replacement) {
        target.clear();
        target.addAll(replacement);
    }

    private static List<Long> nullSafe(List<Long> ids) {
        return ids == null ? List.of() : ids;
    }

    @Transactional(readOnly = true)
    public List<Ref> usedIn(Long id) {
        return agents.findDistinctByCallContexts_IdOrderByNameAsc(id).stream().map(a -> new Ref(a.getId(), a.getName())).toList();
    }

    @Transactional
    public void delete(Long id) {
        List<Ref> users = usedIn(id);
        if (!users.isEmpty()) {
            throw new IllegalStateException("This call context is used by " + users.stream().map(Ref::name).toList()
                    + ". Remove it from those AI agent calls first.");
        }
        repository.deleteById(id);
    }

    /** Names of the call contexts that include the tool, for the Backend tools "Used in" panel. */
    @Transactional(readOnly = true)
    public List<String> namesUsingTool(Long toolId) {
        return repository.findDistinctByTools_IdOrderByNameAsc(toolId).stream().map(CallContext::getName).toList();
    }

    @Transactional(readOnly = true)
    public List<ToolDefinition> allTools() {
        return tools.findAllByOrderByNameAsc();
    }
}
