package com.draftflow.core.repository;

import com.draftflow.core.model.PublishRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface PublishRecordRepository extends JpaRepository<PublishRecord, UUID> {
    List<PublishRecord> findByPipelineRunIdOrderByCreatedAtDesc(UUID pipelineRunId);
}
