package com.example.gptlivecallplayground.live;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Server-side control ("sideband") WebSocket attached to an existing GPT-Live session:
 * {@code wss://api.openai.com/v1/live/sessions/{id}/attach}. The browser keeps the audio and its own data channel;
 * this connection is where the backend receives delegated Responses events and sends tool results.
 */
public class SidebandConnection implements EventSender, AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(SidebandConnection.class);
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    private final WebSocket socket;
    private final JsonMapper mapper;

    private SidebandConnection(WebSocket socket, JsonMapper mapper) {
        this.socket = socket;
        this.mapper = mapper;
    }

    public static SidebandConnection connect(URI uri, String apiKey, JsonMapper mapper, Consumer<String> onMessage,
                                             Consumer<String> onClosed) throws Exception {
        WebSocket.Listener listener = new WebSocket.Listener() {
            private final StringBuilder buffer = new StringBuilder();

            @Override
            public void onOpen(WebSocket webSocket) {
                webSocket.request(1);
            }

            @Override
            public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
                buffer.append(data);
                if (last) {
                    String message = buffer.toString();
                    buffer.setLength(0);
                    try {
                        onMessage.accept(message);
                    } catch (RuntimeException e) {
                        log.error("Sideband message handler failed", e);
                    }
                }
                webSocket.request(1);
                return null;
            }

            @Override
            public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
                onClosed.accept("closed " + statusCode + " " + reason);
                return null;
            }

            @Override
            public void onError(WebSocket webSocket, Throwable error) {
                log.warn("Sideband error: {}", error.toString());
                onClosed.accept("error " + error);
            }
        };
        WebSocket socket = HTTP.newWebSocketBuilder()
                .header("Authorization", "Bearer " + apiKey)
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(uri, listener)
                .get(15, TimeUnit.SECONDS);
        return new SidebandConnection(socket, mapper);
    }

    /** One frame at a time: java.net.http.WebSocket forbids overlapping sends. */
    @Override
    public synchronized void send(JsonNode event) throws Exception {
        socket.sendText(mapper.writeValueAsString(event), true).get(10, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        if (!socket.isOutputClosed()) {
            socket.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
        }
    }
}
