package com.example.gptlivecallplayground.lookup;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * The Test panel of the lookup screen. It runs the saved lookup through {@link LookupExecutor}, the same code path as a
 * call, and returns the result with {@code durationMs}. Under {@code /api/**}, so CSRF is already exempt.
 */
@RestController
@RequestMapping("/api/lookups")
public class AIAgentLookupApiController {
    private final AIAgentLookupService service;
    private final LookupExecutor executor;
    private final JsonMapper mapper;

    public AIAgentLookupApiController(AIAgentLookupService service, LookupExecutor executor, JsonMapper mapper) {
        this.service = service;
        this.executor = executor;
        this.mapper = mapper;
    }

    /** @param arguments the model inputs; @param context the call's customerId / msisdn */
    public record TestRequest(Map<String, Object> arguments, Map<String, String> context) {
    }

    @PostMapping(value = "/{id}/test", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<String> test(@PathVariable Long id, @RequestBody(required = false) TestRequest request) {
        if (service.find(id).isEmpty()) {
            return ResponseEntity.status(404).body("{\"ok\":false,\"error\":{\"code\":\"lookup_unavailable\",\"message\":\"There is no such lookup.\"}}");
        }
        Map<String, Object> arguments = request == null || request.arguments() == null ? Map.of() : request.arguments();
        Map<String, String> context = request == null || request.context() == null ? Map.of() : request.context();
        JsonNode argumentsJson = mapper.valueToTree(arguments);
        LookupContext lookupContext = new LookupContext(blankToNull(context.get("customerId")), blankToNull(context.get("msisdn")));
        return ResponseEntity.ok(mapper.writeValueAsString(executor.test(id, argumentsJson, lookupContext)));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
