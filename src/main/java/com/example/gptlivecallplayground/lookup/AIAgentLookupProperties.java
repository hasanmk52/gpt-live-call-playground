package com.example.gptlivecallplayground.lookup;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * @param sqlDataSources         names a SQL lookup may use (here the only one is {@code default}: the playground's database)
 * @param allowedHosts           hosts a URL lookup may call; empty means any host
 * @param maxToolCallsPerCall    lookups one call may run before the backend answers {@code limit_reached}
 * @param maxResponseBytes       a URL lookup's response may not be larger than this
 */
@ConfigurationProperties("ai-agent-lookup")
public record AIAgentLookupProperties(List<String> sqlDataSources, List<String> allowedHosts,
                                      int maxToolCallsPerCall, long maxResponseBytes) {
    public AIAgentLookupProperties {
        sqlDataSources = sqlDataSources == null ? List.of() : List.copyOf(sqlDataSources);
        allowedHosts = allowedHosts == null ? List.of() : List.copyOf(allowedHosts);
        maxToolCallsPerCall = maxToolCallsPerCall <= 0 ? 20 : maxToolCallsPerCall;
        maxResponseBytes = maxResponseBytes <= 0 ? 1_048_576 : maxResponseBytes;
    }
}
