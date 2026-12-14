package com.example.gptlivecallplayground.tools;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Database-backed tool definition. The JSON schema is stored in PostgreSQL; the behaviour is the AI Agent Lookup it points to ({@code lookupId}). */
@Entity
@Table(name = "backend_tool")
public class ToolDefinition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "technical_name", updatable = false)
    private String technicalName;
    private String name;
    private String description;
    private String whatItDoes;
    private String useWhen;

    @Enumerated(EnumType.STRING)
    @Column(name = "tool_type")
    private ToolType toolType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "parameters_schema")
    private String parametersSchema;

    private boolean enabled = true;

    /** The AI Agent Lookup that answers this tool; a tool without one is not exposed. */
    @Column(name = "lookup_id")
    private Long lookupId;

    protected ToolDefinition() {
    }

    public ToolDefinition(String technicalName) {
        this.technicalName = technicalName;
    }

    public Long getId() { return id; }
    public String getTechnicalName() { return technicalName; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getWhatItDoes() { return whatItDoes; }
    public void setWhatItDoes(String whatItDoes) { this.whatItDoes = whatItDoes; }
    public String getUseWhen() { return useWhen; }
    public void setUseWhen(String useWhen) { this.useWhen = useWhen; }
    public ToolType getToolType() { return toolType; }
    public void setToolType(ToolType toolType) { this.toolType = toolType; }
    public String getParametersSchema() { return parametersSchema; }
    public void setParametersSchema(String parametersSchema) { this.parametersSchema = parametersSchema; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public Long getLookupId() { return lookupId; }
    public void setLookupId(Long lookupId) { this.lookupId = lookupId; }
}
