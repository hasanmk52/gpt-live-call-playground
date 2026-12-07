package com.example.gptlivecallplayground.tools;

import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Validates tool arguments against the small JSON Schema subset the Backend tools screen produces:
 * an object with typed properties (string/number/integer/boolean), optional {@code enum}, {@code required}
 * and {@code additionalProperties:false}.
 */
@Component
public class ArgumentValidator {

    /** @return human readable problems; empty when the arguments are valid */
    public List<String> validate(JsonNode schema, JsonNode arguments) {
        List<String> problems = new ArrayList<>();
        if (arguments == null || !arguments.isObject()) {
            problems.add("Arguments must be a JSON object.");
            return problems;
        }
        JsonNode properties = schema.path("properties");
        Set<String> known = new HashSet<>();
        for (Map.Entry<String, JsonNode> property : properties.properties()) {
            known.add(property.getKey());
        }

        for (JsonNode required : schema.path("required")) {
            String name = required.asString();
            JsonNode value = arguments.get(name);
            if (value == null || value.isNull()) {
                problems.add("Missing required argument '" + name + "'.");
            }
        }

        for (Map.Entry<String, JsonNode> argument : arguments.properties()) {
            String name = argument.getKey();
            JsonNode value = argument.getValue();
            if (!known.contains(name)) {
                if (schema.path("additionalProperties").isBoolean() && !schema.path("additionalProperties").asBoolean()) {
                    problems.add("Unknown argument '" + name + "'.");
                }
                continue;
            }
            if (value.isNull()) {
                continue; // reported above if required
            }
            JsonNode definition = properties.get(name);
            checkType(name, definition.path("type").asString(""), value, problems);
            JsonNode allowed = definition.path("enum");
            if (allowed.isArray() && !allowed.isEmpty()) {
                boolean match = false;
                for (JsonNode option : allowed) {
                    if (option.equals(value)) {
                        match = true;
                        break;
                    }
                }
                if (!match) {
                    problems.add("Argument '" + name + "' must be one of " + allowed + ".");
                }
            }
        }
        return problems;
    }

    private void checkType(String name, String type, JsonNode value, List<String> problems) {
        boolean ok = switch (type) {
            case "string" -> value.isString() && !value.asString().isBlank();
            case "number" -> value.isNumber();
            case "integer" -> value.isIntegralNumber();
            case "boolean" -> value.isBoolean();
            default -> true;
        };
        if (!ok) {
            problems.add("Argument '" + name + "' must be a non-empty " + type + ".");
        }
    }
}
