package com.example.gptlivecallplayground.customer;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;

/** A mock customer whose details fill the {{dynamic variables}} of the customer-info template. */
@Entity
@Table(name = "sample_customer")
public class SampleCustomer {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String label;
    private String name;
    private String packageName;
    private String subscriptionStatus;
    private LocalDate expiryDate;
    private String accountNumber;
    /** The caller's phone number; a lookup can ask for it as the context input {@code msisdn}. */
    private String msisdn;

    protected SampleCustomer() {
    }

    public SampleCustomer(String label, String name, String packageName, String subscriptionStatus,
                          LocalDate expiryDate, String accountNumber) {
        this.label = label;
        this.name = name;
        this.packageName = packageName;
        this.subscriptionStatus = subscriptionStatus;
        this.expiryDate = expiryDate;
        this.accountNumber = accountNumber;
    }

    public Long getId() { return id; }
    public String getLabel() { return label; }
    public String getName() { return name; }
    public String getPackageName() { return packageName; }
    public String getSubscriptionStatus() { return subscriptionStatus; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public String getAccountNumber() { return accountNumber; }
    public String getMsisdn() { return msisdn; }

    public long daysRemaining(LocalDate today) {
        return ChronoUnit.DAYS.between(today, expiryDate);
    }

    /** Values for the variables offered as chips in the editor. */
    public Map<String, String> variables(LocalDate today) {
        return Map.of(
                "name", name,
                "package", packageName,
                "subscription_status", subscriptionStatus,
                "expiry_date", expiryDate.format(DATE),
                "days_remaining", String.valueOf(daysRemaining(today)),
                "account_number", accountNumber);
    }
}
