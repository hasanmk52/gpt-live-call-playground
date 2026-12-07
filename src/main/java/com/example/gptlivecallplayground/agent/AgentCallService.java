package com.example.gptlivecallplayground.agent;

import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.context.CallContext;
import com.example.gptlivecallplayground.context.CallContextRepository;
import com.example.gptlivecallplayground.context.CallResolver;
import com.example.gptlivecallplayground.context.ResolvedCall;
import com.example.gptlivecallplayground.customer.SampleCustomer;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.tools.ToolDefinition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

@Service
public class AgentCallService {
    private final AgentCallRepository agents;
    private final CallContextRepository callContexts;
    private final SampleCustomerRepository customers;
    private final PromptAssembler prompts;
    private final OpenAiProperties properties;

    public AgentCallService(AgentCallRepository agents, CallContextRepository callContexts,
                            SampleCustomerRepository customers, PromptAssembler prompts, OpenAiProperties properties) {
        this.agents = agents;
        this.callContexts = callContexts;
        this.customers = customers;
        this.prompts = prompts;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public List<AgentCall> list() {
        return agents.findAllByOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public List<AgentSummary> summaries() {
        return agents.findAllByOrderByNameAsc().stream().map(a -> {
            ResolvedCall call = CallResolver.resolve(a.getCallContexts());
            return new AgentSummary(a.getId(), a.getName(), a.getDescription(), a.getLiveModel(), a.getVoice(),
                    a.getBackendModel(), a.getReasoningEffort(),
                    a.getCallContexts().stream().map(CallContext::getName).toList(),
                    call.tools().stream().map(ToolDefinition::getName).toList());
        }).toList();
    }

    @Transactional(readOnly = true)
    public AgentCall get(Long id) {
        return agents.findById(id).orElseThrow(() -> new NoSuchElementException("Agent call " + id + " not found"));
    }

    /** The agent with everything its call contexts contribute, ready to be turned into a GPT-Live session. */
    @Transactional(readOnly = true)
    public ResolvedAgent resolve(Long id) {
        AgentCall agent = get(id);
        return new ResolvedAgent(agent, CallResolver.resolve(agent.getCallContexts()));
    }

    /** Defaults for the "create" screen. */
    public AgentForm newForm() {
        AgentForm form = new AgentForm();
        OpenAiProperties.Defaults d = properties.defaults();
        form.setLiveModel(d.liveModel());
        form.setVoice(d.voice());
        form.setBackendModel(d.backendModel());
        form.setReasoningEffort(d.reasoningEffort());
        form.setServiceTier(d.serviceTier());
        return form;
    }

    @Transactional(readOnly = true)
    public AgentForm toForm(Long id) {
        AgentCall agent = get(id);
        AgentForm form = new AgentForm();
        form.setId(agent.getId());
        form.setName(agent.getName());
        form.setDescription(agent.getDescription());
        form.setLiveModel(agent.getLiveModel());
        form.setVoice(agent.getVoice());
        form.setBackendModel(agent.getBackendModel());
        form.setReasoningEffort(agent.getReasoningEffort());
        form.setServiceTier(agent.getServiceTier());
        agent.getCallContexts().forEach(c -> form.getCallContextIds().add(c.getId()));
        return form;
    }

    @Transactional
    public AgentCall save(AgentForm form) {
        AgentCall agent = form.getId() == null ? new AgentCall() : get(form.getId());
        agent.setName(form.getName().strip());
        agent.setDescription(blankToEmpty(form.getDescription()));
        // The live model and service tier come from backend configuration, not from the screen.
        OpenAiProperties.Defaults defaults = properties.defaults();
        if (agent.getLiveModel() == null) {
            agent.setLiveModel(blankToEmpty(form.getLiveModel()).isBlank() ? defaults.liveModel() : form.getLiveModel().strip());
        }
        agent.setVoice(form.getVoice().strip());
        agent.setBackendModel(form.getBackendModel().strip());
        agent.setReasoningEffort(form.getReasoningEffort().strip());
        if (agent.getServiceTier() == null) {
            agent.setServiceTier(blankToEmpty(form.getServiceTier()).isBlank() ? defaults.serviceTier() : form.getServiceTier().strip());
        }
        List<CallContext> picked = orderedContexts(form.getCallContextIds());
        agent.getCallContexts().clear();
        agent.getCallContexts().addAll(picked);
        return agents.save(agent);
    }

    /** Live preview of "What the agent gets" for the picked (possibly unsaved) call contexts and a preview customer. */
    @Transactional(readOnly = true)
    public Map<String, Object> preview(List<Long> callContextIds, Long customerId) {
        List<CallContext> picked = orderedContexts(callContextIds);
        ResolvedCall call = CallResolver.resolve(picked);
        SampleCustomer customer = customerId == null ? null : customers.findById(customerId).orElse(null);

        List<Map<String, Object>> contexts = new ArrayList<>();
        for (CallContext c : picked) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", c.getId());
            entry.put("name", c.getName());
            entry.put("systems", c.getSystemContexts().stream().map(s -> s.getName()).toList());
            entry.put("customerInfos", c.getCustomerInfoContexts().stream().map(s -> s.getName()).toList());
            entry.put("faqs", c.getFaqContexts().stream().map(s -> s.getName()).toList());
            entry.put("tools", c.getTools().stream().map(ToolDefinition::getName).sorted().toList());
            contexts.add(entry);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("contexts", contexts);
        result.put("instructions", prompts.liveInstructions(call, customer));
        result.put("backendInstructions", prompts.backendInstructions(call, customer));
        result.put("tools", call.tools().stream().map(ToolDefinition::getName).toList());
        return result;
    }

    @Transactional
    public void delete(Long id) {
        agents.deleteById(id);
    }

    private List<CallContext> orderedContexts(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        Map<Long, CallContext> byId = callContexts.findAllById(new LinkedHashSet<>(ids)).stream()
                .collect(Collectors.toMap(CallContext::getId, c -> c));
        return new LinkedHashSet<>(ids).stream().map(byId::get).filter(java.util.Objects::nonNull).collect(Collectors.toList());
    }

    private static String blankToEmpty(String value) {
        return value == null ? "" : value.strip();
    }
}
