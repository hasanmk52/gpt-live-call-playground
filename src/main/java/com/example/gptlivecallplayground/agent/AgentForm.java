package com.example.gptlivecallplayground.agent;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.List;

/** Form-binding model for the AI Agent Call screen. {@code callContextIds} is in the order the user picked them. */
public class AgentForm {
    private Long id;
    @NotBlank(message = "Name is required")
    @Size(max = 120)
    private String name;
    private String description = "";
    @NotEmpty(message = "Pick at least one call context")
    private List<Long> callContextIds = new ArrayList<>();
    private String liveModel;
    @NotBlank(message = "Voice is required")
    private String voice;
    @NotBlank(message = "Backend model is required")
    private String backendModel;
    @NotBlank(message = "Reasoning effort is required")
    private String reasoningEffort;
    private String serviceTier = "auto";

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public List<Long> getCallContextIds() { return callContextIds; }
    public void setCallContextIds(List<Long> callContextIds) { this.callContextIds = callContextIds; }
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
}
