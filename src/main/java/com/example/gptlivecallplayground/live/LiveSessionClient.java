package com.example.gptlivecallplayground.live;

import com.example.gptlivecallplayground.config.OpenAiProperties;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** HTTP calls to OpenAI. The secret API key is only ever used here, on the server. */
@Component
public class LiveSessionClient {

    public record CreatedSession(String sessionId, String sdpAnswer) {
    }

    private final OpenAiProperties properties;
    private final JsonMapper mapper;
    private final RestClient http;

    public LiveSessionClient(OpenAiProperties properties, JsonMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        this.http = RestClient.builder().baseUrl(properties.baseUrl()).build();
    }

    /** POST /v1/live/sessions with the session config and the browser's SDP offer; returns session id + SDP answer. */
    public CreatedSession createWebRtcSession(ObjectNode session, String sdpOffer) {
        requireKey();
        ObjectNode body = mapper.createObjectNode();
        body.set("session", session);
        ObjectNode transport = body.putObject("transport");
        transport.put("type", "webrtc");
        transport.put("sdp", sdpOffer);
        try {
            String response = http.post().uri(properties.liveSessionsPath())
                    .header("Authorization", "Bearer " + properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(mapper.writeValueAsString(body))
                    .retrieve().body(String.class);
            JsonNode json = mapper.readTree(response);
            String sessionId = json.path("session").path("id").asString("");
            String answer = json.path("transport").path("sdp").asString("");
            if (sessionId.isEmpty() || answer.isEmpty()) {
                throw new LiveApiException(502, "OpenAI response did not contain session.id and transport.sdp: " + response);
            }
            return new CreatedSession(sessionId, answer);
        } catch (RestClientResponseException e) {
            throw new LiveApiException(e.getStatusCode().value(),
                    "OpenAI returned " + e.getStatusCode().value() + ": " + e.getResponseBodyAsString());
        }
    }

    /** GET /v1/models/{id}: used by the "Check models" button. Returns the HTTP status (200 = usable id). */
    public int modelStatus(String modelId) {
        requireKey();
        try {
            http.get().uri("/v1/models/{id}", modelId)
                    .header("Authorization", "Bearer " + properties.apiKey())
                    .retrieve().toBodilessEntity();
            return 200;
        } catch (RestClientResponseException e) {
            return e.getStatusCode().value();
        }
    }

    private void requireKey() {
        if (!properties.hasApiKey()) {
            throw new IllegalStateException("OPENAI_API_KEY is not set. Export it and restart the application.");
        }
    }
}
