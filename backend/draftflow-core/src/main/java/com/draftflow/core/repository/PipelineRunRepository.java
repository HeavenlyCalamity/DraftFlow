package com.draftflow.core.repository;

import com.draftflow.core.model.PipelineRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PipelineRunRepository extends JpaRepository<PipelineRun, UUID> {
    List<PipelineRun> findAllByOrderByCreatedAtDesc();
}
