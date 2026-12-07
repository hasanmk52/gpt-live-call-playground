package com.example.gptlivecallplayground.live;

import tools.jackson.databind.JsonNode;

/** Records everything that happens in a session for the Debug / Event panel. */
public interface EventLog {
    String IN = "IN";
    String OUT = "OUT";
    String SYSTEM = "SYSTEM";

    String SESSION = "SESSION";
    String DELEGATION = "DELEGATION";
    String TOOL = "TOOL";
    String TRANSCRIPT = "TRANSCRIPT";
    String ERROR = "ERROR";
    String OTHER = "OTHER";

    void log(String sessionId, String direction, String category, String type, String delegationId,
             String summary, JsonNode payload);
}
