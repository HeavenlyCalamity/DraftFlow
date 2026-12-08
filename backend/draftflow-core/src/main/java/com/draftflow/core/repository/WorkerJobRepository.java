package com.draftflow.core.repository;

import com.draftflow.core.model.WorkerJob;
import com.draftflow.core.model.WorkerJobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkerJobRepository extends JpaRepository<WorkerJob, UUID> {
    Optional<WorkerJob> findFirstByStatusOrderByCreatedAtAsc(WorkerJobStatus status);
    List<WorkerJob> findByPipelineRunIdOrderByCreatedAtDesc(UUID pipelineRunId);
}
