package com.example.gptlivecallplayground.lookup;

import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

/** Converts between the stored JSON text of a lookup and its typed pieces. */
@Component
public class AIAgentLookupCodec {
    private final JsonMapper mapper;

    public AIAgentLookupCodec(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public List<AIAgentLookupHeader> headers(AIAgentLookup lookup) {
        String json = lookup.getRequestHeaders();
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return mapper.readValue(json, new TypeReference<List<AIAgentLookupHeader>>() { });
    }

    public List<AIAgentLookupOutput> outputs(AIAgentLookup lookup) {
        String json = lookup.getOutputs();
        if (json == null || json.isBlank()) {
            return List.of();
        }
        return mapper.readValue(json, new TypeReference<List<AIAgentLookupOutput>>() { });
    }

    public AIAgentLookupDefinition toDefinition(AIAgentLookup lookup) {
        return new AIAgentLookupDefinition(lookup.getName(), lookup.getLookupType(), lookup.getDataSource(),
                lookup.getSqlQuery(), lookup.getUrlTemplate(), headers(lookup), outputs(lookup), lookup.getTimeoutMs());
    }

    /** Copies the editable parts of a definition onto the entity (the type is fixed when the entity is created). */
    public void apply(AIAgentLookupDefinition definition, String description, AIAgentLookup lookup) {
        lookup.setName(definition.name().strip());
        lookup.setDescription(description == null ? "" : description.strip());
        lookup.setTimeoutMs(definition.timeoutMs());
        lookup.setOutputs(mapper.writeValueAsString(definition.outputs()));
        if (definition.type() == LookupType.SQL) {
            lookup.setDataSource(definition.dataSource());
            lookup.setSqlQuery(definition.sql() == null ? null : definition.sql().strip());
            lookup.setUrlTemplate(null);
            lookup.setRequestHeaders(null);
        } else {
            lookup.setDataSource(null);
            lookup.setSqlQuery(null);
            lookup.setUrlTemplate(definition.urlTemplate() == null ? null : definition.urlTemplate().strip());
            lookup.setRequestHeaders(mapper.writeValueAsString(definition.headers()));
        }
    }
}
