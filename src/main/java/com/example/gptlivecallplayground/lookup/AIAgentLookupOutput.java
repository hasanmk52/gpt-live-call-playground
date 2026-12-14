package com.example.gptlivecallplayground.lookup;

/** One output field: a JsonPath into the response (URL lookups) or a column label of the first row (SQL lookups). */
public record AIAgentLookupOutput(String name, String path) {
}
