package com.example.gptlivecallplayground.tools;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Arrays;
import java.util.Map;

/** Converts between the Backend tools form (parameter rows) and the JSON schema stored in PostgreSQL. */
@Component
public class ToolSchemas {
    private final JsonMapper mapper;

    public ToolSchemas(JsonMapper mapper) {
        this.mapper = mapper;
    }

    public String toSchema(java.util.List<ToolForm.Param> params) {
        ObjectNode schema = mapper.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        for (ToolForm.Param param : params) {
            if (param.getName() == null || param.getName().isBlank()) {
                continue;
            }
            ObjectNode property = properties.putObject(param.getName().strip());
            property.put("type", switch (param.getType()) {
                case "number" -> "number";
                case "whole_number" -> "integer";
                case "yes_no" -> "boolean";
                default -> "string";
            });
            if (param.getDescription() != null && !param.getDescription().isBlank()) {
                property.put("description", param.getDescription().strip());
            }
            String[] allowed = Arrays.stream(String.valueOf(param.getAllowedValues()).split("[,\\n]"))
                    .map(String::strip).filter(s -> !s.isEmpty()).toArray(String[]::new);
            if (allowed.length > 0 && "text".equals(param.getType())) {
                ArrayNode values = property.putArray("enum");
                for (String value : allowed) {
                    values.add(value);
                }
            }
            if (param.isRequired()) {
                required.add(param.getName().strip());
            }
        }
        schema.put("additionalProperties", false);
        return mapper.writeValueAsString(schema);
    }

    public java.util.List<ToolForm.Param> toParams(String schemaJson) {
        java.util.List<ToolForm.Param> params = new java.util.ArrayList<>();
        JsonNode schema = mapper.readTree(schemaJson);
        java.util.Set<String> required = new java.util.HashSet<>();
        schema.path("required").forEach(n -> required.add(n.asString()));
        for (Map.Entry<String, JsonNode> entry : schema.path("properties").properties()) {
            ToolForm.Param param = new ToolForm.Param();
            param.setName(entry.getKey());
            JsonNode property = entry.getValue();
            param.setType(switch (property.path("type").asString("string")) {
                case "number" -> "number";
                case "integer" -> "whole_number";
                case "boolean" -> "yes_no";
                default -> "text";
            });
            param.setDescription(property.path("description").asString(""));
            StringBuilder allowed = new StringBuilder();
            property.path("enum").forEach(v -> allowed.append(allowed.isEmpty() ? "" : ", ").append(v.asString()));
            param.setAllowedValues(allowed.toString());
            param.setRequired(required.contains(entry.getKey()));
            params.add(param);
        }
        return params;
    }
}
