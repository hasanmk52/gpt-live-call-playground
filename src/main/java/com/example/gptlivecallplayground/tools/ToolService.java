package com.example.gptlivecallplayground.tools;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
public class ToolService {
    private final ToolDefinitionRepository repository;
    private final ToolSchemas schemas;
    private final JdbcClient jdbc;

    public ToolService(ToolDefinitionRepository repository, ToolSchemas schemas, JdbcClient jdbc) {
        this.repository = repository;
        this.schemas = schemas;
        this.jdbc = jdbc;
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

    @Transactional
    public ToolDefinition save(ToolForm form) {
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
