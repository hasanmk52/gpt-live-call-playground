package com.example.gptlivecallplayground.lookup;

import java.util.List;

/**
 * A lookup as the save rules see it, whether it came from the form or from a stored row. The validator and the input
 * parser work on this so both go through the same code.
 */
public record AIAgentLookupDefinition(String name, LookupType type, String dataSource, String sql, String urlTemplate,
                                      List<AIAgentLookupHeader> headers, List<AIAgentLookupOutput> outputs,
                                      Integer timeoutMs) {
    public AIAgentLookupDefinition {
        headers = headers == null ? List.of() : List.copyOf(headers);
        outputs = outputs == null ? List.of() : List.copyOf(outputs);
    }
}
