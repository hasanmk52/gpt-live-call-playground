package com.example.gptlivecallplayground.context;

import com.example.gptlivecallplayground.tools.ToolDefinition;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Flattens ordered call contexts into a {@link ResolvedCall}. Must run inside a transaction (touches lazy collections). */
public final class CallResolver {
    private CallResolver() {
    }

    public static ResolvedCall resolve(List<CallContext> contexts) {
        Map<Long, SystemContext> systems = new LinkedHashMap<>();
        Map<Long, CustomerInfoContext> infos = new LinkedHashMap<>();
        Map<Long, FaqContext> faqs = new LinkedHashMap<>();
        Map<Long, ToolDefinition> tools = new LinkedHashMap<>();
        for (CallContext context : contexts) {
            context.getSystemContexts().forEach(s -> systems.putIfAbsent(s.getId(), s));
            context.getCustomerInfoContexts().forEach(c -> infos.putIfAbsent(c.getId(), c));
            context.getFaqContexts().forEach(f -> faqs.putIfAbsent(f.getId(), f));
            context.getTools().forEach(t -> tools.putIfAbsent(t.getId(), t));
        }
        List<ResolvedCall.Faq> resolvedFaqs = new ArrayList<>();
        for (FaqContext faq : faqs.values()) {
            resolvedFaqs.add(new ResolvedCall.Faq(faq.getIntro() == null ? "" : faq.getIntro(),
                    faq.getItems().stream().map(i -> new ResolvedCall.Item(i.getQuestion(), i.getAnswer())).toList()));
        }
        return new ResolvedCall(
                systems.values().stream().map(SystemContext::getInstructions).toList(),
                infos.values().stream().map(CustomerInfoContext::getTemplate).toList(),
                resolvedFaqs,
                tools.values().stream().sorted(Comparator.comparing(ToolDefinition::getName)).toList());
    }
}
