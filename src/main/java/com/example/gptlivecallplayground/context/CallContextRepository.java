package com.example.gptlivecallplayground.context;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CallContextRepository extends JpaRepository<CallContext, Long> {
    List<CallContext> findAllByOrderByNameAsc();

    // "Used in" lookups: which call contexts include a given section / tool
    List<CallContext> findDistinctBySystemContexts_IdOrderByNameAsc(Long id);

    List<CallContext> findDistinctByCustomerInfoContexts_IdOrderByNameAsc(Long id);

    List<CallContext> findDistinctByFaqContexts_IdOrderByNameAsc(Long id);

    List<CallContext> findDistinctByTools_IdOrderByNameAsc(Long id);
}
