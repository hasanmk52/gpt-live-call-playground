package com.example.gptlivecallplayground.context;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SystemContextRepository extends JpaRepository<SystemContext, Long> {
    List<SystemContext> findAllByOrderByNameAsc();
}
