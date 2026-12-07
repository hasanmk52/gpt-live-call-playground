package com.example.gptlivecallplayground.tools.handlers;

import com.example.gptlivecallplayground.domain.*;
import com.example.gptlivecallplayground.tools.ToolException;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;

import static com.example.gptlivecallplayground.tools.ToolTestSupport.MAPPER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HandlersTest {

    private final TvPackageRepository packages = mock(TvPackageRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);

    private TvPackage premium() {
        TvPackage tvPackage = newInstance(TvPackage.class);
        ReflectionTestUtils.setField(tvPackage, "name", "Premium");
        ReflectionTestUtils.setField(tvPackage, "description", "Flagship");
        ReflectionTestUtils.setField(tvPackage, "monthlyPrice", new BigDecimal("59.99"));
        ReflectionTestUtils.setField(tvPackage, "currency", "USD");
        ReflectionTestUtils.setField(tvPackage, "billingPeriod", "monthly");
        ReflectionTestUtils.setField(tvPackage, "features", "4K; 3 decoders");
        ReflectionTestUtils.setField(tvPackage, "channels", Set.of(new Channel("News 24", "News"), new Channel("Cinema One", "Movies")));
        return tvPackage;
    }

    private static <T> T newInstance(Class<T> type) {
        try {
            var constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode args(String json) {
        return MAPPER.readTree(json);
    }

    @Test
    void listPackageChannelsReturnsSortedChannels() {
        when(packages.findWithChannelsByName("Premium")).thenReturn(Optional.of(premium()));

        JsonNode result = new ListPackageChannelsHandler(packages, MAPPER).execute(args("{\"package_name\":\"Premium\"}"));

        assertThat(result.path("package").asString()).isEqualTo("Premium");
        assertThat(result.path("channel_count").asInt()).isEqualTo(2);
        assertThat(result.path("channels").get(0).path("name").asString()).isEqualTo("Cinema One"); // Movies < News
    }

    @Test
    void listPackageChannelsTrimsInputAndListsAvailablePackagesWhenUnknown() {
        when(packages.findWithChannelsByName(anyString())).thenReturn(Optional.empty());
        when(packages.findAllNames()).thenReturn(java.util.List.of("Basic", "Premium"));

        assertThatThrownBy(() -> new ListPackageChannelsHandler(packages, MAPPER).execute(args("{\"package_name\":\" Gold \"}")))
                .isInstanceOfSatisfying(ToolException.class, e -> {
                    assertThat(e.code()).isEqualTo("package_not_found");
                    assertThat(e.getMessage()).contains("'Gold'").contains("Basic, Premium");
                });
    }

    @Test
    void getPackageDetailsReturnsPriceAndFeatures() {
        when(packages.findWithChannelsByName("Premium")).thenReturn(Optional.of(premium()));

        JsonNode result = new GetPackageDetailsHandler(packages, MAPPER).execute(args("{\"package_name\":\"Premium\"}"));

        assertThat(result.path("price").decimalValue()).isEqualByComparingTo("59.99");
        assertThat(result.path("billing_period").asString()).isEqualTo("monthly");
        assertThat(result.path("features").asString()).contains("4K");
        assertThat(result.path("channel_count").asInt()).isEqualTo(2);
    }

    @Test
    void getPackageDetailsUnknownPackage() {
        when(packages.findWithChannelsByName(anyString())).thenReturn(Optional.empty());
        when(packages.findAllNames()).thenReturn(java.util.List.of("Basic"));

        assertThatThrownBy(() -> new GetPackageDetailsHandler(packages, MAPPER).execute(args("{\"package_name\":\"Nope\"}")))
                .isInstanceOfSatisfying(ToolException.class, e -> assertThat(e.code()).isEqualTo("package_not_found"));
    }

    private Account account(String balance) {
        Account account = newInstance(Account.class);
        ReflectionTestUtils.setField(account, "accountNumber", "ACC-1");
        ReflectionTestUtils.setField(account, "holderName", "Maria");
        ReflectionTestUtils.setField(account, "balance", new BigDecimal(balance));
        ReflectionTestUtils.setField(account, "currency", "USD");
        ReflectionTestUtils.setField(account, "dueDate", LocalDate.of(2026, 12, 1));
        ReflectionTestUtils.setField(account, "lastPayment", new BigDecimal("19.99"));
        ReflectionTestUtils.setField(account, "lastPaymentDate", LocalDate.of(2026, 11, 1));
        return account;
    }

    @Test
    void checkAccountBalanceShowsAmountDue() {
        when(accounts.findByAccountNumberIgnoreCase("ACC-1")).thenReturn(Optional.of(account("19.99")));

        JsonNode result = new CheckAccountBalanceHandler(accounts, MAPPER).execute(args("{\"account_number\":\"ACC-1\"}"));

        assertThat(result.path("balance").decimalValue()).isEqualByComparingTo("19.99");
        assertThat(result.path("balance_status").asString()).isEqualTo("amount_due");
        assertThat(result.path("due_date").asString()).isEqualTo("2026-12-01");
    }

    @Test
    void checkAccountBalanceShowsPaidUpForZeroBalance() {
        when(accounts.findByAccountNumberIgnoreCase("ACC-1")).thenReturn(Optional.of(account("0.00")));

        JsonNode result = new CheckAccountBalanceHandler(accounts, MAPPER).execute(args("{\"account_number\":\"ACC-1\"}"));

        assertThat(result.path("balance_status").asString()).isEqualTo("paid_up");
    }

    @Test
    void checkAccountBalanceUnknownAccount() {
        when(accounts.findByAccountNumberIgnoreCase(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> new CheckAccountBalanceHandler(accounts, MAPPER).execute(args("{\"account_number\":\"X\"}")))
                .isInstanceOfSatisfying(ToolException.class, e -> assertThat(e.code()).isEqualTo("account_not_found"));
    }
}
