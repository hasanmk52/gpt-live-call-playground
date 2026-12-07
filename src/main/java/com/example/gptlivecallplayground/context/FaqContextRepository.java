package com.example.gptlivecallplayground.context;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FaqContextRepository extends JpaRepository<FaqContext, Long> {
    List<FaqContext> findAllByOrderByNameAsc();
}
