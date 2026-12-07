package com.example.gptlivecallplayground.context;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustomerInfoContextRepository extends JpaRepository<CustomerInfoContext, Long> {
    List<CustomerInfoContext> findAllByOrderByNameAsc();
}
