package com.example.gptlivecallplayground.live;

import tools.jackson.databind.JsonNode;

/** Sends a client event to GPT-Live over the server-side (sideband) connection. */
public interface EventSender {
    void send(JsonNode event) throws Exception;
}
