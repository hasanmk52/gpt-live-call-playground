package com.example.gptlivecallplayground.lookup;

import com.example.gptlivecallplayground.customer.SampleCustomer;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import com.example.gptlivecallplayground.mock.MockBillingProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs URL lookups against the playground's own /mock/billing endpoint on a real (random) port. The lookups are saved
 * (committed, because the server threads must see them) and removed again after each test.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LookupExecutorUrlTest {
    @LocalServerPort int port;
    @Autowired LookupExecutor executor;
    @Autowired AIAgentLookupRepository repository;
    @Autowired AIAgentLookupCodec codec;
    @Autowired SampleCustomerRepository customers;
    @Autowired MockBillingProperties mock;
    @Autowired JsonMapper mapper;
    @Autowired javax.sql.DataSource dataSource;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        created.forEach(repository::deleteById);
    }

    private LookupContext maria() {
        SampleCustomer maria = customers.findAll().stream().filter(c -> "ACC-100871".equals(c.getAccountNumber())).findFirst().orElseThrow();
        return new LookupContext(String.valueOf(maria.getId()), maria.getMsisdn());
    }

    private Long save(String suffix, String query, int timeoutMs, String token, AIAgentLookupOutput... outputs) {
        AIAgentLookup lookup = new AIAgentLookup(LookupType.URL_GET);
        codec.apply(new AIAgentLookupDefinition("URL test " + suffix, LookupType.URL_GET, null, null,
                "http://localhost:" + port + "/mock/billing/accounts/{account_number}/balance?customer={customerId}" + query,
                List.of(new AIAgentLookupHeader("Authorization", "Bearer " + token, true), new AIAgentLookupHeader("Accept", "application/json", false)),
                List.of(outputs), timeoutMs), "", lookup);
        Long id = repository.save(lookup).getId();
        created.add(id);
        return id;
    }

    private static final AIAgentLookupOutput[] BALANCE = {
            new AIAgentLookupOutput("balance", "$.data.balance.amount"),
            new AIAgentLookupOutput("currency", "$.data.balance.currency"),
            new AIAgentLookupOutput("due_date", "$.data.nextDueDate")};

    private JsonNode run(Long id, String account, LookupContext context) {
        return executor.execute(id, mapper.createObjectNode().put("account_number", account), context);
    }

    @Test
    void picksThreeFieldsOutOfTheLargeResponse() {
        Long id = save("found", "", 3000, mock.token(), BALANCE);

        JsonNode result = run(id, "ACC-100871", maria());

        assertThat(result.path("ok").asBoolean()).isTrue();
        assertThat(result.path("found").asBoolean()).isTrue();
        assertThat(result.path("result").path("balance").decimalValue()).isEqualByComparingTo("19.99");
        assertThat(result.path("result").path("currency").asString()).isEqualTo("USD");
        assertThat(result.path("result").path("due_date").asString()).matches("\\d{4}-\\d{2}-\\d{2}");
        assertThat(result.path("result").size()).as("only the three picked outputs").isEqualTo(3);
        assertThat(result.has("durationMs")).as("only the Test endpoint adds the duration").isFalse();
    }

    @Test
    void anotherCustomersAccountIsNotFound() {
        Long id = save("other customer", "", 3000, mock.token(), BALANCE);
        SampleCustomer other = customers.findAll().stream().filter(c -> "ACC-100234".equals(c.getAccountNumber())).findFirst().orElseThrow();

        // Maria's account number, but the call is Sample Customer's: the billing API answers 404
        JsonNode result = run(id, "ACC-100871", new LookupContext(String.valueOf(other.getId()), other.getMsisdn()));

        assertThat(result.path("ok").asBoolean()).isTrue();
        assertThat(result.path("found").asBoolean()).isFalse();
        assertThat(result.path("result")).isEmpty();
    }

    @Test
    void unknownAccountIsNotFound() {
        JsonNode result = run(save("unknown account", "", 3000, mock.token(), BALANCE), "ACC-000000", maria());

        assertThat(result.path("found").asBoolean()).isFalse();
    }

    @Test
    void aSlowServiceTimesOutWithTheExactShape() {
        Long id = save("slow", "&delay=1500", 300, mock.token(), BALANCE);

        JsonNode result = run(id, "ACC-100871", maria());

        assertThat(result.path("ok").asBoolean()).isFalse();
        assertThat(result.path("error").path("code").asString()).isEqualTo("timeout");
        assertThat(result.path("error").path("message").asString()).isEqualTo("The lookup did not answer within 300 ms");
    }

    @Test
    void aMissingPathLeavesTheFieldOut() {
        Long id = save("missing path", "", 3000, mock.token(),
                new AIAgentLookupOutput("balance", "$.data.balance.amount"), new AIAgentLookupOutput("nope", "$.data.not.there"));

        JsonNode result = run(id, "ACC-100871", maria());

        assertThat(result.path("found").asBoolean()).isTrue();
        assertThat(result.path("result").has("balance")).isTrue();
        assertThat(result.path("result").has("nope")).isFalse();
    }

    @Test
    void aRejectedTokenIsAnUpstreamErrorThatDoesNotLeakTheHeader() {
        Long id = save("bad token", "", 3000, "wrong-secret-value", BALANCE);

        JsonNode result = run(id, "ACC-100871", maria());

        assertThat(result.path("ok").asBoolean()).isFalse();
        assertThat(result.path("error").path("code").asString()).isEqualTo("upstream_error");
        assertThat(result.toString()).doesNotContain("wrong-secret-value").doesNotContain(mock.token());
    }

    @Test
    void aMissingModelInputIsInvalidArgumentsAndTheModelCannotChooseTheCustomer() {
        Long id = save("args", "", 3000, mock.token(), BALANCE);

        JsonNode missing = executor.execute(id, mapper.createObjectNode(), maria());
        assertThat(missing.path("error").path("code").asString()).isEqualTo("invalid_arguments");

        // customerId sent by the model is dropped: the call's customer is used, so this is still "not found" for Maria's number
        SampleCustomer other = customers.findAll().stream().filter(c -> "ACC-100234".equals(c.getAccountNumber())).findFirst().orElseThrow();
        JsonNode sneaky = executor.execute(id, mapper.createObjectNode().put("account_number", "ACC-100871")
                .put("customerId", maria().customerId()), new LookupContext(String.valueOf(other.getId()), null));
        assertThat(sneaky.path("found").asBoolean()).isFalse();
    }

    @Test
    void aDeletedLookupIsUnavailable() {
        JsonNode result = run(-1L, "ACC-100871", maria());

        assertThat(result.path("error").path("code").asString()).isEqualTo("lookup_unavailable");
    }

    @Test
    void aHostThatIsNotOnTheAllowListIsRefusedBeforeAnyRequest() {
        Long id = save("allow list", "", 3000, mock.token(), BALANCE);
        LookupExecutor strict = new LookupExecutor(repository, codec,
                new AIAgentLookupProperties(List.of("default"), List.of("billing.example.com"), 20, 1_048_576), dataSource, mapper);

        JsonNode result = strict.execute(id, mapper.createObjectNode().put("account_number", "ACC-100871"), maria());

        assertThat(result.path("error").path("code").asString()).isEqualTo("upstream_error");
        assertThat(result.path("error").path("message").asString()).isEqualTo("The lookup's host is not allowed.");
    }

    @Test
    void aResponseLargerThanTheLimitIsAnUpstreamError() {
        Long id = save("too large", "", 3000, mock.token(), BALANCE);
        LookupExecutor tiny = new LookupExecutor(repository, codec,
                new AIAgentLookupProperties(List.of("default"), List.of(), 20, 100), dataSource, mapper);

        JsonNode result = tiny.execute(id, mapper.createObjectNode().put("account_number", "ACC-100871"), maria());

        assertThat(result.path("error").path("code").asString()).isEqualTo("upstream_error");
        assertThat(result.path("error").path("message").asString()).isEqualTo("The service's answer is too large.");
    }
}
