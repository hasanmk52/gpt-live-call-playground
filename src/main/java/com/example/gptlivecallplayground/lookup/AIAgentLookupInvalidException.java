package com.example.gptlivecallplayground.lookup;

import java.util.List;

/** A lookup that breaks the save rules; carries each problem with the form field it belongs to. */
public class AIAgentLookupInvalidException extends RuntimeException {
    private final transient List<AIAgentLookupValidator.Violation> violations;

    public AIAgentLookupInvalidException(List<AIAgentLookupValidator.Violation> violations) {
        super(violations.isEmpty() ? "Invalid lookup" : violations.get(0).message());
        this.violations = List.copyOf(violations);
    }

    public List<AIAgentLookupValidator.Violation> violations() {
        return violations;
    }
}
