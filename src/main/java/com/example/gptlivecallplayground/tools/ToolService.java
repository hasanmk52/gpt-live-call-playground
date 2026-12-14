package com.example.gptlivecallplayground.tools;

import com.example.gptlivecallplayground.lookup.AIAgentLookup;
import com.example.gptlivecallplayground.lookup.AIAgentLookupInput;
import com.example.gptlivecallplayground.lookup.AIAgentLookupInputUtil;
import com.example.gptlivecallplayground.lookup.AIAgentLookupService;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ToolService {
    private final ToolDefinitionRepository repository;
    private final ToolSchemas schemas;
    private final JdbcClient jdbc;
    private final AIAgentLookupService lookups;

    public ToolService(ToolDefinitionRepository repository, ToolSchemas schemas, JdbcClient jdbc, AIAgentLookupService lookups) {
        this.repository = repository;
        this.schemas = schemas;
        this.jdbc = jdbc;
        this.lookups = lookups;
    }

    public List<ToolDefinition> list() {
        return repository.findAllByOrderByNameAsc();
    }

    public ToolDefinition get(Long id) {
        return repository.findById(id).orElseThrow(() -> new NoSuchElementException("Tool " + id + " not found"));
    }

    public ToolForm toForm(Long id) {
        ToolDefinition tool = get(id);
        ToolForm form = new ToolForm();
        form.setId(tool.getId());
        form.setName(tool.getName());
        form.setDescription(tool.getDescription());
        form.setWhatItDoes(tool.getWhatItDoes());
        form.setUseWhen(tool.getUseWhen());
        form.setTechnicalName(tool.getTechnicalName());
        form.setToolType(tool.getToolType());
        form.setEnabled(tool.isEnabled());
        form.setLookupId(tool.getLookupId());
        form.setParameters(schemas.toParams(tool.getParametersSchema()));
        return form;
    }

    /** Names of the call contexts that use the tool ("Used in" panel). */
    public List<String> usedIn(Long toolId) {
        return jdbc.sql("""
                        SELECT c.name FROM call_context c JOIN call_context_tool t ON t.call_context_id = c.id
                        WHERE t.tool_id = :id ORDER BY c.name""")
                .param("id", toolId).query(String.class).list();
    }

    /**
     * Only LOOKUP tools have a lookup, and every input the model must fill has to be a parameter of the tool
     * (otherwise the lookup could never run). Inputs filled from the call (customerId, msisdn) need no parameter.
     */
    private void checkLookup(ToolForm form) {
        if (form.getLookupId() == null) {
            return;
        }
        if (form.getToolType() != ToolType.LOOKUP) {
            throw new ToolFieldException("lookupId", "Only tools that look something up can use a lookup");
        }
        AIAgentLookup lookup = lookups.find(form.getLookupId())
                .orElseThrow(() -> new ToolFieldException("lookupId", "That lookup no longer exists"));
        Set<String> parameterNames = form.getParameters().stream()
                .map(ToolForm.Param::getName).filter(name -> name != null && !name.isBlank()).map(String::strip)
                .collect(Collectors.toSet());
        for (AIAgentLookupInput input : AIAgentLookupInputUtil.modelInputs(lookups.inputs(lookup))) {
            if (!parameterNames.contains(input.name())) {
                throw new ToolFieldException("lookupId", "Lookup input '" + input.name() + "' has no tool parameter with that name");
            }
        }
    }

    @Transactional
    public ToolDefinition save(ToolForm form) {
        checkLookup(form);
        ToolDefinition tool;
        if (form.getId() == null) {
            if (repository.existsByTechnicalName(form.getTechnicalName())) {
                throw new IllegalArgumentException("A tool with technical name '" + form.getTechnicalName() + "' already exists");
            }
            tool = new ToolDefinition(form.getTechnicalName());
        } else {
            tool = get(form.getId()); // technical name is immutable after saving
        }
        tool.setName(form.getName().strip());
        tool.setDescription(form.getDescription() == null ? "" : form.getDescription().strip());
        tool.setWhatItDoes(form.getWhatItDoes().strip());
        tool.setUseWhen(form.getUseWhen() == null ? "" : form.getUseWhen().strip());
        tool.setToolType(form.getToolType());
        tool.setEnabled(form.isEnabled());
        tool.setLookupId(form.getLookupId());
        tool.setParametersSchema(schemas.toSchema(form.getParameters()));
        return repository.save(tool);
    }

    @Transactional
    public void delete(Long id) {
        if (!usedIn(id).isEmpty()) {
            throw new IllegalStateException("The tool is used by " + usedIn(id) + ". Remove it from those call contexts first.");
        }
        repository.deleteById(id);
    }
}
