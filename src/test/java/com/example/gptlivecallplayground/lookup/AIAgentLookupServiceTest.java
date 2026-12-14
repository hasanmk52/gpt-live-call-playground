package com.example.gptlivecallplayground.lookup;

import com.example.gptlivecallplayground.tools.ToolDefinition;
import com.example.gptlivecallplayground.tools.ToolDefinitionRepository;
import com.example.gptlivecallplayground.tools.ToolFieldException;
import com.example.gptlivecallplayground.tools.ToolForm;
import com.example.gptlivecallplayground.tools.ToolService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Against the real local PostgreSQL: the seeded lookups and the lookup / tool save rules. */
@SpringBootTest
@Transactional
class AIAgentLookupServiceTest {
    @Autowired AIAgentLookupService service;
    @Autowired AIAgentLookupRepository repository;
    @Autowired AIAgentLookupCodec codec;
    @Autowired AIAgentLookupValidator validator;
    @Autowired ToolService tools;
    @Autowired ToolDefinitionRepository toolRepository;

    @Test
    void everySeededLookupPassesTheSaveRules() {
        List<AIAgentLookup> all = repository.findAll();
        assertThat(all).extracting(AIAgentLookup::getName).contains("Account balance (billing API)",
                "Account balance (SQL)", "Package details", "Package channels");
        for (AIAgentLookup lookup : all) {
            assertThat(validator.validate(codec.toDefinition(lookup))).as(lookup.getName()).isEmpty();
        }
    }

    @Test
    void seededToolsUseTheirLookups() {
        assertThat(toolRepository.findByTechnicalName("check_account_balance").orElseThrow().getLookupId())
                .isEqualTo(repository.findByNameIgnoreCase("Account balance (billing API)").orElseThrow().getId());
        assertThat(toolRepository.findByTechnicalName("get_package_details").orElseThrow().getLookupId()).isNotNull();
        assertThat(toolRepository.findByTechnicalName("list_package_channels").orElseThrow().getLookupId()).isNotNull();
    }

    @Test
    void billingLookupNeedsTheAccountNumberFromTheModelAndTheCustomerFromTheCall() {
        AIAgentLookup billing = repository.findByNameIgnoreCase("Account balance (billing API)").orElseThrow();
        assertThat(service.inputs(billing)).containsExactly(
                new AIAgentLookupInput("account_number", false), new AIAgentLookupInput("customerId", true));
    }

    @Test
    void createUpdateKeepsBlankSecretTypeIsFixedAndDeleteIsRefusedWhileUsed() {
        // create
        AIAgentLookupForm form = urlForm("Crud test lookup", "Bearer first");
        Long id = service.save(form).getId();
        assertThat(codec.headers(service.get(id))).extracting(AIAgentLookupHeader::value).contains("Bearer first");

        // the form never carries a secret value, only "value set"
        AIAgentLookupForm shown = service.toForm(id);
        AIAgentLookupForm.Header secret = shown.getHeaders().stream().filter(AIAgentLookupForm.Header::isSecret).findFirst().orElseThrow();
        assertThat(secret.getValue()).isNull();
        assertThat(secret.isValueSet()).isTrue();

        // update with a blank secret keeps the stored value; the type posted on update is ignored
        shown.setName("Crud test lookup renamed");
        shown.setType(LookupType.SQL);
        service.save(shown);
        AIAgentLookup updated = service.get(id);
        assertThat(updated.getName()).isEqualTo("Crud test lookup renamed");
        assertThat(updated.getLookupType()).isEqualTo(LookupType.URL_GET);
        assertThat(codec.headers(updated)).filteredOn(AIAgentLookupHeader::secret).extracting(AIAgentLookupHeader::value)
                .containsExactly("Bearer first");

        // a non-blank secret replaces it
        AIAgentLookupForm replace = service.toForm(id);
        replace.getHeaders().stream().filter(AIAgentLookupForm.Header::isSecret).findFirst().orElseThrow().setValue("Bearer second");
        service.save(replace);
        assertThat(codec.headers(service.get(id))).filteredOn(AIAgentLookupHeader::secret).extracting(AIAgentLookupHeader::value)
                .containsExactly("Bearer second");

        // names are unique
        assertThatThrownBy(() -> service.save(urlForm("crud TEST lookup renamed", "x")))
                .isInstanceOf(AIAgentLookupInvalidException.class).hasMessageContaining("already exists");

        // delete is refused while a tool uses the lookup, and allowed afterwards
        ToolDefinition tool = toolRepository.findByTechnicalName("list_package_channels").orElseThrow();
        Long original = tool.getLookupId();
        tool.setLookupId(id);
        toolRepository.saveAndFlush(tool);
        assertThatThrownBy(() -> service.delete(id)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("List channels in a package");
        tool.setLookupId(original);
        toolRepository.saveAndFlush(tool);
        service.delete(id);
        assertThat(repository.findById(id)).isEmpty();
    }

    @Test
    void toolMustHaveAParameterForEveryModelInputOfItsLookup() {
        ToolForm form = tools.toForm(toolRepository.findByTechnicalName("get_package_details").orElseThrow().getId());
        form.getParameters().get(0).setName("something_else");      // the lookup needs :package_name
        assertThatThrownBy(() -> tools.save(form)).isInstanceOf(ToolFieldException.class)
                .hasMessage("Lookup input 'package_name' has no tool parameter with that name");
    }

    @Test
    void contextInputsNeedNoToolParameter() {
        ToolForm form = tools.toForm(toolRepository.findByTechnicalName("check_account_balance").orElseThrow().getId());
        // customerId comes from the call; only account_number must be a parameter
        assertThat(form.getParameters()).extracting(ToolForm.Param::getName).containsExactly("account_number");
        tools.save(form);
    }

    private static AIAgentLookupForm urlForm(String name, String secret) {
        AIAgentLookupForm form = new AIAgentLookupForm();
        form.setName(name);
        form.setType(LookupType.URL_GET);
        form.setUrlTemplate("https://billing.example.com/accounts/{account_number}");
        AIAgentLookupForm.Header auth = new AIAgentLookupForm.Header();
        auth.setName("Authorization");
        auth.setValue(secret);
        auth.setSecret(true);
        AIAgentLookupForm.Header accept = new AIAgentLookupForm.Header();
        accept.setName("Accept");
        accept.setValue("application/json");
        form.getHeaders().addAll(List.of(auth, accept));
        AIAgentLookupForm.Output out = new AIAgentLookupForm.Output();
        out.setName("balance");
        out.setPath("$.balance");
        form.getOutputs().add(out);
        return form;
    }
}
