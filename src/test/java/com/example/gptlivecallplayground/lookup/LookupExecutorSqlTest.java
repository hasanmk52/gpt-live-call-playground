package com.example.gptlivecallplayground.lookup;

import com.example.gptlivecallplayground.customer.SampleCustomer;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** SQL lookups on the local PostgreSQL: the seeded ones, plus statements saved straight to the repository (bypassing the save rules). */
@SpringBootTest
class LookupExecutorSqlTest {
    @Autowired LookupExecutor executor;
    @Autowired AIAgentLookupRepository repository;
    @Autowired AIAgentLookupCodec codec;
    @Autowired SampleCustomerRepository customers;
    @Autowired JdbcClient jdbc;
    @Autowired JsonMapper mapper;

    private final List<Long> created = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        created.forEach(repository::deleteById);
    }

    private SampleCustomer customer(String account) {
        return customers.findAll().stream().filter(c -> account.equals(c.getAccountNumber())).findFirst().orElseThrow();
    }

    private LookupContext context(SampleCustomer customer) {
        return new LookupContext(String.valueOf(customer.getId()), customer.getMsisdn());
    }

    private Long seeded(String name) {
        return repository.findByNameIgnoreCase(name).orElseThrow().getId();
    }

    /** Saved without the validator, as a hand-edited row would be: the read-only transaction is the real guard. */
    private Long raw(String name, String sql, int timeoutMs, String... outputs) {
        AIAgentLookup lookup = new AIAgentLookup(LookupType.SQL);
        codec.apply(new AIAgentLookupDefinition("SQL test " + name, LookupType.SQL, "default", sql, null, List.of(),
                java.util.Arrays.stream(outputs).map(o -> new AIAgentLookupOutput(o, o)).toList(), timeoutMs), "", lookup);
        Long id = repository.save(lookup).getId();
        created.add(id);
        return id;
    }

    private JsonNode args(String key, String value) {
        return mapper.createObjectNode().put(key, value);
    }

    @Test
    void foundReadsColumnsOfTheFirstRowWithNumbersAndDatesConverted() {
        JsonNode result = executor.execute(seeded("Account balance (SQL)"), args("account_number", "ACC-100871"), context(customer("ACC-100871")));

        assertThat(result.path("ok").asBoolean()).isTrue();
        assertThat(result.path("found").asBoolean()).isTrue();
        assertThat(result.path("result").path("balance").isNumber()).isTrue();
        assertThat(result.path("result").path("balance").decimalValue()).isEqualByComparingTo("19.99");
        assertThat(result.path("result").path("currency").asString()).isEqualTo("USD");
        assertThat(result.path("result").path("due_date").asString()).matches("\\d{4}-\\d{2}-\\d{2}");
    }

    @Test
    void noRowIsFoundFalseAndAnotherCustomersAccountIsNotReadable() {
        // Maria's account number asked for as a different customer
        JsonNode other = executor.execute(seeded("Account balance (SQL)"), args("account_number", "ACC-100871"), context(customer("ACC-100234")));
        assertThat(other.path("ok").asBoolean()).isTrue();
        assertThat(other.path("found").asBoolean()).isFalse();
        assertThat(other.path("result")).isEmpty();

        JsonNode unknown = executor.execute(seeded("Package details"), args("package_name", "Gold"), context(customer("ACC-100871")));
        assertThat(unknown.path("found").asBoolean()).isFalse();
    }

    @Test
    void packageLookupsAnswerCaseInsensitively() {
        JsonNode channels = executor.execute(seeded("Package channels"), args("package_name", "premium"), context(customer("ACC-100871")));
        assertThat(channels.path("result").path("package").asString()).isEqualTo("Premium");
        assertThat(channels.path("result").path("channel_count").asInt()).isEqualTo(21);
        assertThat(channels.path("result").path("channels").asString()).contains(", ");

        JsonNode details = executor.execute(seeded("Package details"), args("package_name", "BASIC"), context(customer("ACC-100871")));
        assertThat(details.path("result").path("package").asString()).isEqualTo("Basic");
        assertThat(details.path("result").path("monthly_price").isNumber()).isTrue();
    }

    @Test
    void aWritingStatementFailsUnderTheReadOnlyTransactionAndTheRowSurvives() {
        BigDecimal before = jdbc.sql("SELECT balance FROM demo_account WHERE account_no = 'ACC-100871'").query(BigDecimal.class).single();
        Long id = raw("writer", "UPDATE demo_account SET balance = 0 WHERE account_no = :account_number RETURNING balance", 3000, "balance");

        JsonNode result = executor.execute(id, args("account_number", "ACC-100871"), new LookupContext("2", null));

        assertThat(result.path("ok").asBoolean()).isFalse();
        assertThat(result.path("error").path("code").asString()).isEqualTo("upstream_error");
        BigDecimal after = jdbc.sql("SELECT balance FROM demo_account WHERE account_no = 'ACC-100871'").query(BigDecimal.class).single();
        assertThat(after).isEqualByComparingTo(before);
    }

    @Test
    void aWritingCteAlsoFails() {
        BigDecimal before = jdbc.sql("SELECT balance FROM demo_account WHERE account_no = 'ACC-100552'").query(BigDecimal.class).single();
        Long id = raw("cte writer", "WITH w AS (UPDATE demo_account SET balance = 1 WHERE account_no = 'ACC-100552' RETURNING balance) SELECT balance FROM w", 3000, "balance");

        JsonNode result = executor.execute(id, mapper.createObjectNode(), new LookupContext("3", null));

        assertThat(result.path("error").path("code").asString()).isEqualTo("upstream_error");
        assertThat(jdbc.sql("SELECT balance FROM demo_account WHERE account_no = 'ACC-100552'").query(BigDecimal.class).single())
                .isEqualByComparingTo(before);
    }

    @Test
    void aSlowStatementTimesOutWithinTheLookupsLimit() {
        Long id = raw("slow", "SELECT pg_sleep(3) AS slept", 200, "slept");

        long started = System.nanoTime();
        JsonNode result = executor.execute(id, mapper.createObjectNode(), new LookupContext("2", null));
        long millis = (System.nanoTime() - started) / 1_000_000;

        assertThat(result.path("error").path("code").asString()).isEqualTo("timeout");
        assertThat(result.path("error").path("message").asString()).isEqualTo("The lookup did not answer within 200 ms");
        assertThat(millis).as("cut off long before the 3 s the statement wanted").isLessThan(2500);
    }

    @Test
    void aMissingColumnLeavesTheFieldOut() {
        Long id = raw("columns", "SELECT 1 AS present", 3000, "present", "absent");

        JsonNode result = executor.execute(id, mapper.createObjectNode(), new LookupContext("2", null));

        assertThat(result.path("result").path("present").asInt()).isEqualTo(1);
        assertThat(result.path("result").has("absent")).isFalse();
    }

    @Test
    void contextInputsAreBoundAsStringsAndMustBeKnown() {
        Long id = seeded("Account balance (SQL)");

        JsonNode unknown = executor.execute(id, args("account_number", "ACC-100871"), new LookupContext(null, null));

        assertThat(unknown.path("error").path("code").asString()).isEqualTo("invalid_arguments");
    }

    @Test
    void testVariantAddsTheDuration() {
        JsonNode result = executor.test(seeded("Package details"), args("package_name", "Basic"), context(customer("ACC-100871")));

        assertThat(result.path("durationMs").isNumber()).isTrue();
    }
}
