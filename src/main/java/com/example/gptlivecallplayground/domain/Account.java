package com.example.gptlivecallplayground.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "account")
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String accountNumber;
    private String holderName;
    private BigDecimal balance;
    private String currency;
    private LocalDate dueDate;
    private BigDecimal lastPayment;
    private LocalDate lastPaymentDate;

    protected Account() {
    }

    public Long getId() { return id; }
    public String getAccountNumber() { return accountNumber; }
    public String getHolderName() { return holderName; }
    public BigDecimal getBalance() { return balance; }
    public String getCurrency() { return currency; }
    public LocalDate getDueDate() { return dueDate; }
    public BigDecimal getLastPayment() { return lastPayment; }
    public LocalDate getLastPaymentDate() { return lastPaymentDate; }
}
