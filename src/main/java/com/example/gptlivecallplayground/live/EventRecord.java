package com.example.gptlivecallplayground.live;

import tools.jackson.databind.JsonNode;

/** One row of the Debug / Event panel. */
public record EventRecord(long seq, String time, String direction, String category, String type,
                          String delegationId, String summary, JsonNode payload) {
}
