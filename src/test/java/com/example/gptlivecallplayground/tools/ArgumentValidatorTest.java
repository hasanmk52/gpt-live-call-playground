package com.example.gptlivecallplayground.tools;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.MAPPER;
import static org.assertj.core.api.Assertions.assertThat;

class ArgumentValidatorTest {
    private final ArgumentValidator validator = new ArgumentValidator();

    private JsonNode json(String text) {
        return MAPPER.readTree(text);
    }

    private static final String SCHEMA = """
            {"type":"object","properties":{
               "package_name":{"type":"string"},
               "months":{"type":"integer"},
               "category":{"type":"string","enum":["billing","technical"]},
               "urgent":{"type":"boolean"}},
             "required":["package_name"],"additionalProperties":false}""";

    @Test
    void acceptsValidArguments() {
        assertThat(validator.validate(json(SCHEMA), json("{\"package_name\":\"Premium\",\"months\":3,\"category\":\"billing\",\"urgent\":true}")))
                .isEmpty();
    }

    @Test
    void reportsMissingRequiredArgument() {
        assertThat(validator.validate(json(SCHEMA), json("{}"))).containsExactly("Missing required argument 'package_name'.");
    }

    @Test
    void treatsNullAsMissing() {
        assertThat(validator.validate(json(SCHEMA), json("{\"package_name\":null}"))).hasSize(1);
    }

    @Test
    void rejectsBlankString() {
        assertThat(validator.validate(json(SCHEMA), json("{\"package_name\":\"  \"}"))).hasSize(1);
    }

    @Test
    void rejectsWrongTypes() {
        assertThat(validator.validate(json(SCHEMA), json("{\"package_name\":5,\"months\":\"three\",\"urgent\":\"yes\"}")))
                .hasSize(3);
    }

    @Test
    void rejectsValueOutsideEnum() {
        assertThat(validator.validate(json(SCHEMA), json("{\"package_name\":\"x\",\"category\":\"sales\"}")))
                .singleElement().asString().contains("must be one of");
    }

    @Test
    void rejectsUnknownArgumentsWhenAdditionalPropertiesFalse() {
        assertThat(validator.validate(json(SCHEMA), json("{\"package_name\":\"x\",\"extra\":1}")))
                .containsExactly("Unknown argument 'extra'.");
    }

    @Test
    void rejectsNonObjectArguments() {
        assertThat(validator.validate(json(SCHEMA), json("[1,2]"))).containsExactly("Arguments must be a JSON object.");
    }
}
