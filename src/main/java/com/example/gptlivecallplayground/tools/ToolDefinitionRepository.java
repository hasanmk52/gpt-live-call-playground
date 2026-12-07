package com.example.gptlivecallplayground.tools;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ToolDefinitionRepository extends JpaRepository<ToolDefinition, Long> {
    Optional<ToolDefinition> findByTechnicalName(String technicalName);

    boolean existsByTechnicalName(String technicalName);

    List<ToolDefinition> findAllByOrderByNameAsc();
}
