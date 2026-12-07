package com.example.gptlivecallplayground;

import com.example.gptlivecallplayground.agent.AgentCall;
import com.example.gptlivecallplayground.agent.AgentCallService;
import com.example.gptlivecallplayground.agent.ResolvedAgent;
import com.example.gptlivecallplayground.context.*;
import com.example.gptlivecallplayground.customer.SampleCustomer;
import com.example.gptlivecallplayground.customer.SampleCustomerRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.transaction.annotation.Transactional;
import com.example.gptlivecallplayground.agent.PromptAssembler;
import com.example.gptlivecallplayground.tools.ToolDefinition;
import com.example.gptlivecallplayground.tools.ToolExecutor;
import com.example.gptlivecallplayground.tools.ToolRegistry;
import com.example.gptlivecallplayground.tools.ToolResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests against the real local PostgreSQL database (Flyway migrations V1-V5 + Hibernate validation).
 * No OpenAI call is made.
 */
@SpringBootTest
class GptLiveCallPlaygroundApplicationTests {
    @Autowired AgentCallService agents;
    @Autowired ToolRegistry registry;
    @Autowired ToolExecutor executor;
    @Autowired PromptAssembler prompts;
    @Autowired JsonMapper mapper;
    @Autowired SystemContextService systems;
    @Autowired CustomerInfoContextService infos;
    @Autowired CallContextService callContexts;
    @Autowired SampleCustomerRepository customers;
    @PersistenceContext EntityManager entityManager;

    @Test
    void contextLoads() {
    }

    @Test
    void seededToolsAreExposedBecauseTheyHaveHandlers() {
        assertThat(registry.exposedTools()).extracting(ToolDefinition::getTechnicalName)
                .containsExactlyInAnyOrder("check_account_balance", "get_package_details", "list_package_channels");
    }

    @Test
    void migratedAgentResolvesItsContextsOnceEach() {
        AgentCall agent = agents.list().stream().filter(a -> a.getName().equals("Upgrade offer call")).findFirst().orElseThrow();

        ResolvedAgent resolved = agents.resolve(agent.getId());
        ResolvedCall call = resolved.call();

        assertThat(call.systems()).isNotEmpty();
        assertThat(call.customerInfos()).isNotEmpty();
        // regression: FAQ rows must not be multiplied by joins
        assertThat(call.faqs()).isNotEmpty();
        assertThat(call.faqs().get(0).items()).hasSize(3);
        // the tool selection is editable, so only check that nothing is duplicated or unknown
        assertThat(call.tools()).extracting(ToolDefinition::getTechnicalName)
                .doesNotHaveDuplicates()
                .isSubsetOf("check_account_balance", "get_package_details", "list_package_channels");
        SampleCustomer customer = customers.findAll().get(0);
        assertThat(prompts.liveInstructions(call, customer)).contains("## Customer info").contains("Customer name: ").doesNotContain("{{");
        // openai.backend-instructions is bound from application.yaml; by default the backend (tool) model gets only that text
        assertThat(prompts.backendInstructions(call, customer)).contains("reasoning backend of a voice agent")
                .doesNotContain("## Customer info").doesNotContain("Account number: ACC-").doesNotContain("## FAQ");
    }

    @Test
    @Transactional
    void callContextKeepsThePickOrderOfEachSectionList() {
        Long first = systems.save(systemForm("Order test A")).getId();
        Long second = systems.save(systemForm("Order test B")).getId();
        Long infoId = infos.save(infoForm("Order test info")).getId();
        CallContextForm form = new CallContextForm();
        form.setName("Order test context");
        form.setSystemIds(new ArrayList<>(List.of(second, first)));      // picked B, then A
        form.setCustomerInfoIds(new ArrayList<>(List.of(infoId)));
        Long id = callContexts.save(form).getId();
        entityManager.flush();
        entityManager.clear();

        assertThat(callContexts.toForm(id).getSystemIds()).containsExactly(second, first);
    }

    @Test
    @Transactional
    void aSectionCannotBeDeletedWhileACallContextUsesIt() {
        Long systemId = systems.save(systemForm("In use test")).getId();
        CallContextForm form = new CallContextForm();
        form.setName("Uses it");
        form.setSystemIds(new ArrayList<>(List.of(systemId)));
        callContexts.save(form);
        entityManager.flush();

        assertThatThrownBy(() -> systems.delete(systemId)).isInstanceOf(IllegalStateException.class).hasMessageContaining("Uses it");
    }

    private static SystemContextForm systemForm(String name) {
        SystemContextForm form = new SystemContextForm();
        form.setName(name);
        form.setInstructions("Be brief.");
        return form;
    }

    private static CustomerInfoContextForm infoForm(String name) {
        CustomerInfoContextForm form = new CustomerInfoContextForm();
        form.setName(name);
        form.setTemplate("Name: {{name}}");
        return form;
    }

    @Test
    void listPackageChannelsRunsAgainstSeededData() {
        ToolResult result = executor.execute("list_package_channels", "{\"package_name\":\"premium\"}", null);

        assertThat(result.ok()).isTrue();
        JsonNode json = mapper.readTree(result.outputJson());
        assertThat(json.path("result").path("package").asString()).isEqualTo("Premium");
        assertThat(json.path("result").path("channel_count").asInt()).isEqualTo(21);
    }

    @Test
    void unknownPackageReturnsHelpfulErrorListingPackages() {
        ToolResult result = executor.execute("get_package_details", "{\"package_name\":\"Gold\"}", Set.of("get_package_details"));

        assertThat(result.ok()).isFalse();
        assertThat(result.errorCode()).isEqualTo("package_not_found");
        assertThat(result.outputJson()).contains("Basic").contains("Premium");
    }

    @Test
    void accountBalanceRunsAgainstSeededData() {
        ToolResult result = executor.execute("check_account_balance", "{\"account_number\":\"ACC-100552\"}", null);

        JsonNode json = mapper.readTree(result.outputJson());
        assertThat(json.path("ok").asBoolean()).isTrue();
        assertThat(json.path("result").path("balance_status").asString()).isEqualTo("amount_due");
    }
}
