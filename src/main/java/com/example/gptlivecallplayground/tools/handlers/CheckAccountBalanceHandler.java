package com.example.gptlivecallplayground.tools.handlers;

import com.example.gptlivecallplayground.domain.Account;
import com.example.gptlivecallplayground.domain.AccountRepository;
import com.example.gptlivecallplayground.tools.ToolException;
import com.example.gptlivecallplayground.tools.ToolHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public class CheckAccountBalanceHandler implements ToolHandler {
    public static final String NAME = "check_account_balance";

    private final AccountRepository accounts;
    private final JsonMapper mapper;

    public CheckAccountBalanceHandler(AccountRepository accounts, JsonMapper mapper) {
        this.accounts = accounts;
        this.mapper = mapper;
    }

    @Override
    public String toolName() {
        return NAME;
    }

    @Override
    public JsonNode execute(JsonNode arguments) {
        String accountNumber = arguments.path("account_number").asString().strip();
        Account account = accounts.findByAccountNumberIgnoreCase(accountNumber)
                .orElseThrow(() -> new ToolException("account_not_found",
                        "No account with number '" + accountNumber + "'."));

        ObjectNode result = mapper.createObjectNode();
        result.put("account_number", account.getAccountNumber());
        result.put("holder_name", account.getHolderName());
        result.put("balance", account.getBalance());
        result.put("currency", account.getCurrency());
        result.put("balance_status", account.getBalance().signum() > 0 ? "amount_due" : "paid_up");
        if (account.getDueDate() != null) {
            result.put("due_date", account.getDueDate().toString());
        }
        if (account.getLastPayment() != null) {
            result.put("last_payment", account.getLastPayment());
            result.put("last_payment_date", String.valueOf(account.getLastPaymentDate()));
        }
        return result;
    }
}
