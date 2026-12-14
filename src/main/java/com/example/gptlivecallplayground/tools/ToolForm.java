package com.example.gptlivecallplayground.tools;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.util.ArrayList;
import java.util.List;

/** Form-binding model for the Backend tools screen; parameters are turned into the stored JSON schema. */
public class ToolForm {
    private Long id;
    @NotBlank(message = "Name is required")
    private String name;
    private String description = "";
    @NotBlank(message = "'What it does' is required")
    private String whatItDoes;
    private String useWhen = "";
    @NotBlank(message = "Technical name is required")
    @Pattern(regexp = "^[a-z][a-z0-9_]*$", message = "Use lowercase letters, digits and underscores, starting with a letter")
    private String technicalName;
    private ToolType toolType = ToolType.LOOKUP;
    private boolean enabled = true;
    private Long lookupId;
    private List<Param> parameters = new ArrayList<>();

    public static class Param {
        private String name = "";
        /** text | number | whole_number | yes_no */
        private String type = "text";
        private String description = "";
        /** One value per line / comma separated; empty means any value. */
        private String allowedValues = "";
        private boolean required;

        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getAllowedValues() { return allowedValues; }
        public void setAllowedValues(String allowedValues) { this.allowedValues = allowedValues; }
        public boolean isRequired() { return required; }
        public void setRequired(boolean required) { this.required = required; }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getWhatItDoes() { return whatItDoes; }
    public void setWhatItDoes(String whatItDoes) { this.whatItDoes = whatItDoes; }
    public String getUseWhen() { return useWhen; }
    public void setUseWhen(String useWhen) { this.useWhen = useWhen; }
    public String getTechnicalName() { return technicalName; }
    public void setTechnicalName(String technicalName) { this.technicalName = technicalName; }
    public ToolType getToolType() { return toolType; }
    public void setToolType(ToolType toolType) { this.toolType = toolType; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Long getLookupId() { return lookupId; }
    public void setLookupId(Long lookupId) { this.lookupId = lookupId; }
    public List<Param> getParameters() { return parameters; }
    public void setParameters(List<Param> parameters) { this.parameters = parameters; }
}
