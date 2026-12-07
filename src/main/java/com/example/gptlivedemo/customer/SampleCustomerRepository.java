package com.example.gptlivedemo.customer;

import org.springframework.data.jpa.repository.JpaRepository;

public interface SampleCustomerRepository extends JpaRepository<SampleCustomer, Long> {
}
