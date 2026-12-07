package com.example.gptlivecallplayground.agent;

import com.example.gptlivecallplayground.config.OpenAiProperties;
import com.example.gptlivecallplayground.context.ResolvedCall;
import com.example.gptlivecallplayground.customer.SampleCustomer;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PromptAssemblerTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneOffset.UTC);
    private static OpenAiProperties props(String backend) {
        return props(backend, true, true); // the sections are switched on explicitly here; the real default is off
    }

    private static OpenAiProperties props(String backend, boolean customerInfo, boolean faq) {
        return new OpenAiProperties("k", "https://api.openai.com", "/v1/live/sessions",
                new OpenAiProperties.Defaults("gpt-live-1", "marin", "gpt-6-luna", "low", "auto"),
                new OpenAiProperties.Options(java.util.List.of(), java.util.List.of(), java.util.List.of()), backend, customerInfo, faq);
    }

    private final PromptAssembler assembler = new PromptAssembler(clock, props("Use the provided tools. Be brief."));
    private final SampleCustomer customer = new SampleCustomer("Sample (Premium)", "Sample Customer", "Premium",
            "Active", LocalDate.of(2026, 11, 30), "ACC-100234");

    private static ResolvedCall call(List<String> systems, List<String> infos, List<ResolvedCall.Faq> faqs) {
        return new ResolvedCall(systems, infos, faqs, List.of());
    }

    private static ResolvedCall.Faq faq(String intro, String q, String a) {
        return new ResolvedCall.Faq(intro, List.of(new ResolvedCall.Item(q, a)));
    }

    @Test
    void fillsDynamicVariables() {
        String text = assembler.fill(
                "Name: {{name}} | {{ package }} | {{subscription_status}} | {{expiry_date}} | {{days_remaining}} days | {{account_number}}", customer);

        assertThat(text).isEqualTo("Name: Sample Customer | Premium | Active | 30 Nov 2026 | 28 days | ACC-100234");
    }

    @Test
    void leavesUnknownVariablesAndHandlesNoCustomer() {
        assertThat(assembler.fill("Hi {{nickname}}, {{name}}", customer)).isEqualTo("Hi {{nickname}}, Sample Customer");
        assertThat(assembler.fill("Hi {{name}}", null)).isEqualTo("Hi {{name}}");
        assertThat(assembler.fill(null, customer)).isEmpty();
    }

    @Test
    void liveInstructionsJoinSystemCustomerInfoThenFaqInOrder() {
        String text = assembler.liveInstructions(call(List.of("Be brief."), List.of("Customer: {{name}}"),
                List.of(faq("Use these answers.", "How do I pay?", "Online."))), customer);

        assertThat(text).containsSubsequence("Be brief.", "## Customer info", "Customer: Sample Customer", "## FAQ",
                "Use these answers.", "Q: How do I pay?", "A: Online.");
    }

    @Test
    void systemSectionsAlsoGetDynamicVariablesFilledIn() {
        String text = assembler.liveInstructions(call(List.of("Greet {{name}}."), List.of(), List.of()), customer);

        assertThat(text).isEqualTo("Greet Sample Customer.");
    }

    @Test
    void sectionsAreGroupedBySectionKindKeepingTheirOrder() {
        String text = assembler.liveInstructions(call(List.of("System A", "System B"), List.of("Info 1", "Info 2"),
                List.of(faq("", "Q1?", "A1"), faq("Second intro", "Q2?", "A2"))), customer);

        assertThat(text).containsSubsequence("System A", "System B", "## Customer info", "Info 1", "Info 2", "## FAQ",
                "Q: Q1?", "Second intro", "Q: Q2?");
        assertThat(text.split("## Customer info", -1)).hasSize(2);
        assertThat(text.split("## FAQ", -1)).hasSize(2);
    }

    @Test
    void emptySectionsAreOmitted() {
        String text = assembler.liveInstructions(call(List.of("Be brief."), List.of(), List.of()), customer);

        assertThat(text).isEqualTo("Be brief.").doesNotContain("## Customer info").doesNotContain("## FAQ");
    }

    @Test
    void backendInstructionsTellTheBackendToUseToolsAndAnswerBriefly() {
        String text = assembler.backendInstructions(call(List.of("Voice-only system text."), List.of("Customer: {{name}}"), List.of()), customer);

        assertThat(text).startsWith("Use the provided tools. Be brief.").containsSubsequence("## Customer info", "Customer: Sample Customer")
                .as("the backend model never gets the voice System text").doesNotContain("Voice-only system text.");
    }

    @Test
    void backendInstructionsAppendFaqAndFallBackWhenConfigIsBlank() {
        String text = new PromptAssembler(clock, props("  ")).backendInstructions(
                call(List.of(), List.of("Account: {{account_number}}"), List.of(faq("", "How do I pay?", "Online."))), customer);

        assertThat(text).startsWith(PromptAssembler.FALLBACK_BACKEND_INSTRUCTIONS)
                .contains("Account: ACC-100234").contains("Q: How do I pay?");
    }

    @Test
    void backendCopiesOfCustomerInfoAndFaqCanBeSwitchedOffWithoutTouchingTheVoicePrompt() {
        ResolvedCall call = call(List.of("Be brief."), List.of("Account: {{account_number}}"), List.of(faq("", "How do I pay?", "Online.")));

        String lean = new PromptAssembler(clock, props("Use tools.", false, false)).backendInstructions(call, customer);
        String infoOnly = new PromptAssembler(clock, props("Use tools.", true, false)).backendInstructions(call, customer);
        String faqOnly = new PromptAssembler(clock, props("Use tools.", false, true)).backendInstructions(call, customer);

        assertThat(lean).isEqualTo("Use tools.");
        assertThat(infoOnly).contains("Account: ACC-100234").doesNotContain("## FAQ");
        assertThat(faqOnly).contains("Q: How do I pay?").doesNotContain("## Customer info");
        assertThat(new PromptAssembler(clock, props("Use tools.", false, false)).liveInstructions(call, customer))
                .contains("## Customer info").contains("## FAQ");
    }

    @Test
    void backendCopiesAreOffWhenTheFlagsAreNotConfigured() {
        OpenAiProperties unset = new OpenAiProperties("k", "https://api.openai.com", "/v1/live/sessions", null, null, "Use tools.", null, null);

        assertThat(new PromptAssembler(clock, unset).backendInstructions(
                call(List.of(), List.of("Account: {{account_number}}"), List.of(faq("", "Q?", "A."))), customer)).isEqualTo("Use tools.");
    }
}
