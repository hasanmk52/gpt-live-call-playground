package com.example.gptlivecallplayground.lookup;

import java.util.ArrayList;
import java.util.List;

/** Secret headers are write-only: the stored value is kept when the form sends none, and is never handed out. */
public final class AIAgentLookupHeaderUtil {

    /** A header as shown to a client. A secret never carries its value; {@code valueSet} says one is stored. */
    public record View(String name, String value, boolean secret, boolean valueSet) {
    }

    private AIAgentLookupHeaderUtil() {
    }

    /**
     * A secret header submitted with a blank value keeps the stored value of the header with the same name (ignoring
     * case); a non-blank value replaces it. Run this before validating.
     */
    public static List<AIAgentLookupHeader> mergeSecrets(List<AIAgentLookupHeader> submitted, List<AIAgentLookupHeader> stored) {
        List<AIAgentLookupHeader> merged = new ArrayList<>();
        for (AIAgentLookupHeader header : submitted) {
            if (header.secret() && isBlank(header.value()) && header.name() != null) {
                String kept = stored.stream()
                        .filter(old -> old.name() != null && old.name().equalsIgnoreCase(header.name().strip()))
                        .map(AIAgentLookupHeader::value).findFirst().orElse(null);
                merged.add(new AIAgentLookupHeader(header.name(), kept, true));
            } else {
                merged.add(header);
            }
        }
        return merged;
    }

    /** Whether a value is stored for a header with this name (used to show "value set"). */
    public static boolean valueSet(List<AIAgentLookupHeader> stored, String name) {
        return name != null && stored.stream().anyMatch(old -> old.name() != null && old.name().equalsIgnoreCase(name.strip())
                && !isBlank(old.value()));
    }

    public static List<View> toViews(List<AIAgentLookupHeader> headers) {
        return headers.stream()
                .map(h -> new View(h.name(), h.secret() ? null : h.value(), h.secret(), h.secret() && !isBlank(h.value())))
                .toList();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
