package com.example.gptlivecallplayground.lookup;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AIAgentLookupRepository extends JpaRepository<AIAgentLookup, Long> {
    List<AIAgentLookup> findAllByOrderByNameAsc();

    Optional<AIAgentLookup> findByNameIgnoreCase(String name);
}
