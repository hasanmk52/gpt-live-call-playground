package com.example.gptlivecallplayground.agent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgentCallRepository extends JpaRepository<AgentCall, Long> {
    List<AgentCall> findAllByOrderByNameAsc();

    List<AgentCall> findDistinctByCallContexts_IdOrderByNameAsc(Long callContextId);
}
