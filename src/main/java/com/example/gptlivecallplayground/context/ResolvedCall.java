package com.example.gptlivecallplayground.context;

import com.example.gptlivecallplayground.tools.ToolDefinition;

import java.util.List;

/**
 * Everything an AI agent call gives the agent, flattened from its picked call contexts: the sections in pick order
 * (a section picked more than once appears once) and the union of their tools. Plain data, safe to use outside a transaction.
 */
public record ResolvedCall(List<String> systems, List<String> customerInfos, List<Faq> faqs, List<ToolDefinition> tools) {

    public record Faq(String intro, List<Item> items) {
    }

    public record Item(String question, String answer) {
    }
}
