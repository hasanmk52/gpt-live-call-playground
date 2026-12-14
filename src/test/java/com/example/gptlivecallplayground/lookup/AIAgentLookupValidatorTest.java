package com.example.gptlivecallplayground.lookup;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class AIAgentLookupValidatorTest {
    private final AIAgentLookupValidator validator =
            new AIAgentLookupValidator(new AIAgentLookupProperties(List.of("default"), List.of(), 20, 1_048_576));

    private static final List<AIAgentLookupOutput> SQL_OUT = List.of(new AIAgentLookupOutput("balance", "balance"));
    private static final List<AIAgentLookupOutput> URL_OUT = List.of(new AIAgentLookupOutput("balance", "$.data.balance"));

    private static AIAgentLookupDefinition sql(String sql) {
        return new AIAgentLookupDefinition("L", LookupType.SQL, "default", sql, null, List.of(), SQL_OUT, 3000);
    }

    private static AIAgentLookupDefinition url(String url) {
        return new AIAgentLookupDefinition("L", LookupType.URL_GET, null, null, url, List.of(), URL_OUT, 3000);
    }

    private static AIAgentLookupDefinition urlWith(List<AIAgentLookupHeader> headers, List<AIAgentLookupOutput> outputs, Integer timeout) {
        return new AIAgentLookupDefinition("L", LookupType.URL_GET, null, null, "https://billing.example.com/a/{id}", headers, outputs, timeout);
    }

    /** definition, the form field that must be reported (null = valid), a fragment of the message */
    static Stream<Arguments> cases() {
        return Stream.of(
                // --- valid ---
                Arguments.of("SQL with named binds", sql("SELECT a.balance AS balance FROM demo_account a WHERE a.account_no = :account_number AND a.customer_id = :customerId"), null, null),
                Arguments.of("SQL ::text cast is not a bind", sql("SELECT :a::text AS balance"), null, null),
                Arguments.of("SQL starting with WITH", sql("WITH x AS (SELECT 1 AS balance) SELECT balance FROM x"), null, null),
                Arguments.of("a semicolon inside a literal is still refused", sql("SELECT 'delete; me' AS balance WHERE :a = 'insert'"), "sqlQuery", "no ';'"),
                Arguments.of("write word inside a string literal", sql("SELECT 'delete me' AS balance WHERE :a = 'insert'"), null, null),
                Arguments.of("URL with placeholders in path and query", url("https://billing.example.com/accounts/{account_number}/balance?customer={customerId}"), null, null),
                // --- SQL rules ---
                Arguments.of("positional ? bind", sql("SELECT balance FROM demo_account WHERE account_no = ?"), "sqlQuery", "not ?"),
                Arguments.of("named and positional mixed", sql("SELECT balance FROM demo_account WHERE account_no = :a AND customer_id = ?"), "sqlQuery", "not ?"),
                Arguments.of("two statements", sql("SELECT 1; SELECT 2"), "sqlQuery", "one statement"),
                Arguments.of("delete", sql("DELETE FROM demo_account"), "sqlQuery", "SELECT or WITH"),
                Arguments.of("write inside a select", sql("SELECT balance FROM demo_account WHERE a = :a FOR UPDATE"), "sqlQuery", "only read data"),
                Arguments.of("data-modifying CTE", sql("WITH x AS (UPDATE demo_account SET balance = 0 RETURNING balance) SELECT balance FROM x"), "sqlQuery", "'update' is not allowed"),
                Arguments.of("comment", sql("SELECT 1 -- hi"), "sqlQuery", "comments"),
                Arguments.of("block comment", sql("SELECT /* x */ 1"), "sqlQuery", "comments"),
                Arguments.of("dollar quote", sql("SELECT $$x$$"), "sqlQuery", "comments"),
                Arguments.of("pg_sleep", sql("SELECT pg_sleep(5)"), "sqlQuery", "may not call 'pg_sleep'"),
                Arguments.of("lookup configuration", sql("SELECT request_headers FROM ai_agent_lookup"), "sqlQuery", "lookup configuration"),
                Arguments.of("blank SQL", sql("  "), "sqlQuery", "required"),
                Arguments.of("unknown data source", new AIAgentLookupDefinition("L", LookupType.SQL, "datamart", "SELECT 1 AS balance", null, List.of(), SQL_OUT, 3000), "dataSource", "default"),
                Arguments.of("URL template on a SQL lookup", new AIAgentLookupDefinition("L", LookupType.SQL, "default", "SELECT 1 AS balance", "https://x.example.com/", List.of(), SQL_OUT, 3000), "urlTemplate", "cannot have a URL"),
                Arguments.of("headers on a SQL lookup", new AIAgentLookupDefinition("L", LookupType.SQL, "default", "SELECT 1 AS balance", null, List.of(new AIAgentLookupHeader("A", "b", false)), SQL_OUT, 3000), "headers", "cannot have request headers"),
                // --- URL rules ---
                Arguments.of("placeholder in the host", url("http://{host}/balance"), "urlTemplate", "Placeholders are only allowed in the path and query"),
                Arguments.of("placeholder in the port", url("http://example.com:{port}/balance"), "urlTemplate", "Placeholders are only allowed in the path and query"),
                Arguments.of("placeholder in the scheme", url("{scheme}://example.com/balance"), "urlTemplate", "Placeholders are only allowed in the path and query"),
                Arguments.of("credentials in the URL", url("http://user:pass@example.com/x"), "urlTemplate", "secret request header"),
                Arguments.of("not http", url("ftp://example.com/x"), "urlTemplate", "http:// or https://"),
                Arguments.of("blank URL", url(" "), "urlTemplate", "required"),
                Arguments.of("URL too long", url("https://example.com/" + "a".repeat(2000)), "urlTemplate", "at most 2000"),
                Arguments.of("bad input name", url("https://example.com/{a-b}"), "urlTemplate", "Input name 'a-b'"),
                Arguments.of("SQL on a URL lookup", new AIAgentLookupDefinition("L", LookupType.URL_GET, null, "SELECT 1", "https://example.com/", List.of(), URL_OUT, 3000), "sqlQuery", "cannot have SQL"),
                Arguments.of("duplicate header ignoring case", urlWith(List.of(new AIAgentLookupHeader("Accept", "a", false), new AIAgentLookupHeader("accept", "b", false)), URL_OUT, 3000), "headers[1].name", "twice"),
                Arguments.of("header without a value", urlWith(List.of(new AIAgentLookupHeader("Authorization", "", true)), URL_OUT, 3000), "headers[0].value", "required"),
                Arguments.of("header without a name", urlWith(List.of(new AIAgentLookupHeader(" ", "x", false)), URL_OUT, 3000), "headers[0].name", "required"),
                // --- outputs and timeout (both types) ---
                Arguments.of("no outputs", urlWith(List.of(), List.of(), 3000), "outputs", "at least one"),
                Arguments.of("output name with capital", urlWith(List.of(), List.of(new AIAgentLookupOutput("Balance", "$.a")), 3000), "outputs[0].name", "lowercase"),
                Arguments.of("duplicate output name", urlWith(List.of(), List.of(new AIAgentLookupOutput("a", "$.a"), new AIAgentLookupOutput("a", "$.b")), 3000), "outputs[1].name", "used twice"),
                Arguments.of("URL output path without $", urlWith(List.of(), List.of(new AIAgentLookupOutput("a", "data.a")), 3000), "outputs[0].path", "starts with $"),
                Arguments.of("blank output path", urlWith(List.of(), List.of(new AIAgentLookupOutput("a", " ")), 3000), "outputs[0].path", "required"),
                Arguments.of("timeout too small", urlWith(List.of(), URL_OUT, 50), "timeoutMs", "between 100 and 8000"),
                Arguments.of("timeout too large", urlWith(List.of(), URL_OUT, 9000), "timeoutMs", "between 100 and 8000")
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void saveRules(String label, AIAgentLookupDefinition definition, String field, String messagePart) {
        List<AIAgentLookupValidator.Violation> problems = validator.validate(definition);
        if (field == null) {
            assertThat(problems).isEmpty();
        } else {
            assertThat(problems).anySatisfy(p -> {
                assertThat(p.field()).isEqualTo(field);
                assertThat(p.message()).contains(messagePart);
            });
        }
    }

    @Test
    void nameIsRequired() {
        AIAgentLookupDefinition blank = new AIAgentLookupDefinition(" ", LookupType.SQL, "default", "SELECT 1 AS balance", null, List.of(), SQL_OUT, 3000);
        assertThat(validator.validate(blank)).extracting(AIAgentLookupValidator.Violation::field).contains("name");
    }

    @Test
    void inputsAreFoundInOrderWithoutRepeatsAndContextOnesAreMarked() {
        AIAgentLookupDefinition url = url("https://x.example.com/{account_number}/b?c={customerId}&again={account_number}");
        assertThat(AIAgentLookupInputUtil.parse(url)).containsExactly(
                new AIAgentLookupInput("account_number", false), new AIAgentLookupInput("customerId", true));

        AIAgentLookupDefinition sql = sql("SELECT :msisdn::text AS balance, :a AS x WHERE :msisdn IS NOT NULL");
        assertThat(AIAgentLookupInputUtil.parse(sql)).containsExactly(
                new AIAgentLookupInput("msisdn", true), new AIAgentLookupInput("a", false));
    }

    @Test
    void headerToStringHidesTheValue() {
        assertThat(new AIAgentLookupHeader("Authorization", "Bearer very-secret", true).toString()).doesNotContain("very-secret");
    }

    @Test
    void blankSecretKeepsTheStoredValueIgnoringCaseAndANewValueReplacesIt() {
        List<AIAgentLookupHeader> stored = List.of(new AIAgentLookupHeader("Authorization", "Bearer old", true));
        List<AIAgentLookupHeader> kept = AIAgentLookupHeaderUtil.mergeSecrets(
                List.of(new AIAgentLookupHeader("authorization", "", true)), stored);
        assertThat(kept.get(0).value()).isEqualTo("Bearer old");
        List<AIAgentLookupHeader> replaced = AIAgentLookupHeaderUtil.mergeSecrets(
                List.of(new AIAgentLookupHeader("Authorization", "Bearer new", true)), stored);
        assertThat(replaced.get(0).value()).isEqualTo("Bearer new");
    }

    @Test
    void secretHeaderViewNeverCarriesTheValue() {
        List<AIAgentLookupHeaderUtil.View> views = AIAgentLookupHeaderUtil.toViews(List.of(
                new AIAgentLookupHeader("Authorization", "Bearer x", true), new AIAgentLookupHeader("Accept", "application/json", false)));
        assertThat(views.get(0).value()).isNull();
        assertThat(views.get(0).valueSet()).isTrue();
        assertThat(views.get(1).value()).isEqualTo("application/json");
    }
}
