package com.example.gptlivecallplayground.agent;

import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.context.ResolvedCall;
import com.example.gptlivecallplayground.customer.SampleCustomer;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Concatenates the picked System, Customer-info and FAQ sections into the instruction text, grouped by section:
 * all System sections, then one "Customer info" block, then one "FAQ" block. Dynamic variables such as
 * {@code {{name}}} are filled from the chosen customer (in System and Customer-info text); unknown variables are left untouched.
 */
@Component
public class PromptAssembler {
    public static final List<String> VARIABLES =
            List.of("name", "package", "subscription_status", "expiry_date", "days_remaining", "account_number");
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{\\s*([a-z_]+)\\s*}}");

    /** Used only if openai.backend-instructions is left empty in the configuration. */
    static final String FALLBACK_BACKEND_INSTRUCTIONS =
            "You are the reasoning backend of a voice agent on a phone call. Use the provided tools instead of guessing "
                    + "and answer in one or two short sentences that can be spoken aloud.";

    private final Clock clock;
    private final OpenAiProperties properties;

    public PromptAssembler(Clock clock, OpenAiProperties properties) {
        this.clock = clock;
        this.properties = properties;
    }

    /** Fills {{variables}} for the customer; without a customer the text is returned unchanged. */
    public String fill(String text, SampleCustomer customer) {
        if (text == null) {
            return "";
        }
        if (customer == null) {
            return text;
        }
        Map<String, String> values = customer.variables(LocalDate.now(clock));
        Matcher matcher = VARIABLE.matcher(text);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String value = values.getOrDefault(matcher.group(1), matcher.group());
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    /** Instructions for the GPT-Live voice model: System, then Customer info, then FAQ. */
    public String liveInstructions(ResolvedCall call, SampleCustomer customer) {
        StringBuilder text = new StringBuilder();
        List<String> systems = call.systems().stream().map(s -> fill(s, customer).strip()).filter(s -> !s.isEmpty()).toList();
        text.append(String.join("\n\n", systems));
        appendCustomerInfo(text, call, customer);
        appendFaq(text, call);
        return text.toString();
    }

    /**
     * Instructions for the delegated Responses backend model (a different model from GPT-Live, so it gets its own
     * prompt): the wording from {@code openai.backend-instructions}, then the customer info and FAQ unless switched off
     * with {@code openai.backend-include-customer-info} / {@code openai.backend-include-faq} (the voice model always gets both).
     */
    public String backendInstructions(ResolvedCall call, SampleCustomer customer) {
        String base = properties.backendInstructions();
        StringBuilder text = new StringBuilder(base == null || base.isBlank() ? FALLBACK_BACKEND_INSTRUCTIONS : base.strip());
        if (properties.includeCustomerInfoInBackend()) {
            appendCustomerInfo(text, call, customer);
        }
        if (properties.includeFaqInBackend()) {
            appendFaq(text, call);
        }
        return text.toString();
    }

    private void appendCustomerInfo(StringBuilder text, ResolvedCall call, SampleCustomer customer) {
        List<String> infos = call.customerInfos().stream().map(s -> fill(s, customer).strip()).filter(s -> !s.isEmpty()).toList();
        if (!infos.isEmpty()) {
            text.append(text.isEmpty() ? "" : "\n\n").append("## Customer info\n").append(String.join("\n\n", infos));
        }
    }

    private void appendFaq(StringBuilder text, ResolvedCall call) {
        boolean any = call.faqs().stream().anyMatch(f -> !f.items().isEmpty() || !f.intro().isBlank());
        if (!any) {
            return;
        }
        text.append(text.isEmpty() ? "" : "\n\n").append("## FAQ\n");
        for (ResolvedCall.Faq faq : call.faqs()) {
            if (!faq.intro().isBlank()) {
                text.append(faq.intro().strip()).append("\n");
            }
            for (ResolvedCall.Item item : faq.items()) {
                text.append("\nQ: ").append(item.question().strip()).append("\nA: ").append(item.answer().strip()).append("\n");
            }
        }
    }
}
