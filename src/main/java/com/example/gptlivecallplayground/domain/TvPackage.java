package com.example.gptlivecallplayground.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "tv_package")
public class TvPackage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    private BigDecimal monthlyPrice;
    private String currency;
    private String billingPeriod;
    private String features;

    @ManyToMany
    @JoinTable(name = "package_channel",
            joinColumns = @JoinColumn(name = "package_id"),
            inverseJoinColumns = @JoinColumn(name = "channel_id"))
    private Set<Channel> channels = new LinkedHashSet<>();

    protected TvPackage() {
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public BigDecimal getMonthlyPrice() { return monthlyPrice; }
    public String getCurrency() { return currency; }
    public String getBillingPeriod() { return billingPeriod; }
    public String getFeatures() { return features; }
    public Set<Channel> getChannels() { return channels; }
}
