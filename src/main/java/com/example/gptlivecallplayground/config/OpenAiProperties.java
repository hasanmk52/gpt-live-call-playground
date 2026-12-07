package com.example.gptlivecallplayground.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * OpenAI connection settings. The API key lives only on the server (read from OPENAI_API_KEY) and is never
 * rendered into a page or returned from an endpoint.
 */
@ConfigurationProperties(prefix = "openai")
public record OpenAiProperties(String apiKey, String baseUrl, String liveSessionsPath, Defaults defaults,
                               Options options, String backendInstructions,
                               Boolean backendIncludeCustomerInfo, Boolean backendIncludeFaq) {

    /** Choices offered in the dropdowns of the Agent Configuration screen. */
    public record Options(java.util.List<String> voices, java.util.List<String> backendModels,
                          java.util.List<String> reasoningEfforts) {
    }

    public record Defaults(String liveModel, String voice, String backendModel, String reasoningEffort,
                           String serviceTier) {
    }

    /** Whether the Customer info is appended to the backend (tool) model's instructions. Defaults to false. */
    public boolean includeCustomerInfoInBackend() {
        return Boolean.TRUE.equals(backendIncludeCustomerInfo);
    }

    /** Whether the FAQ is appended to the backend (tool) model's instructions. Defaults to false. */
    public boolean includeFaqInBackend() {
        return Boolean.TRUE.equals(backendIncludeFaq);
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** wss:// URL of the server-side "sideband" control connection for a session. */
    public String attachUrl(String sessionId) {
        String ws = baseUrl.replaceFirst("^http", "ws");
        return ws + liveSessionsPath + "/" + sessionId + "/attach";
    }
}
