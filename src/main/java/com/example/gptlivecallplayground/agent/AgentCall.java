package com.example.gptlivecallplayground.agent;

import com.example.gptlivecallplayground.context.CallContext;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;

/**
 * One configurable AI agent call: the ordered call contexts it uses (which bring the System, Customer info and FAQ
 * sections and the backend tools) plus the voice and the tool-selection model settings.
 */
@Entity
@Table(name = "agent_call")
public class AgentCall {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private String description;
    private String liveModel;
    private String voice;
    private String backendModel;
    private String reasoningEffort;
    private String serviceTier;

    @ManyToMany
    @JoinTable(name = "agent_call_context", joinColumns = @JoinColumn(name = "agent_call_id"),
            inverseJoinColumns = @JoinColumn(name = "call_context_id"))
    @OrderColumn(name = "position")
    private List<CallContext> callContexts = new ArrayList<>();

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLiveModel() { return liveModel; }
    public void setLiveModel(String liveModel) { this.liveModel = liveModel; }
    public String getVoice() { return voice; }
    public void setVoice(String voice) { this.voice = voice; }
    public String getBackendModel() { return backendModel; }
    public void setBackendModel(String backendModel) { this.backendModel = backendModel; }
    public String getReasoningEffort() { return reasoningEffort; }
    public void setReasoningEffort(String reasoningEffort) { this.reasoningEffort = reasoningEffort; }
    public String getServiceTier() { return serviceTier; }
    public void setServiceTier(String serviceTier) { this.serviceTier = serviceTier; }
    public List<CallContext> getCallContexts() { return callContexts; }
}
