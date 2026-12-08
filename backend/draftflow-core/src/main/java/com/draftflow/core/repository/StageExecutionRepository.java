package com.draftflow.core.repository;

import com.draftflow.core.model.StageExecution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface StageExecutionRepository extends JpaRepository<StageExecution, UUID> {
    List<StageExecution> findByPipelineRunIdOrderByStartedAtAsc(UUID pipelineRunId);
}
