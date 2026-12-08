package com.draftflow.core.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "pipeline_runs")
public class PipelineRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "topic_prompt", nullable = false, columnDefinition = "TEXT")
    private String topicPrompt;

    @Column(name = "niche", nullable = false, length = 120)
    private String niche;

    @Enumerated(EnumType.STRING)
    @Column(name = "aspect_ratio", nullable = false, length = 32)
    private AspectRatio aspectRatio = AspectRatio.PORTRAIT_9_16;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private PipelineStatus status = PipelineStatus.CREATED;

    @Column(name = "auto_approve", nullable = false)
    private boolean autoApprove = false;

    @Column(name = "research_brief_json", columnDefinition = "TEXT")
    private String researchBriefJson;

    @Column(name = "storyboard_json", columnDefinition = "TEXT")
    private String storyboardJson;

    @Column(name = "critic_score")
    private Integer criticScore;

    @Column(name = "critic_feedback", columnDefinition = "TEXT")
    private String criticFeedback;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public String getTopicPrompt() { return topicPrompt; }
    public void setTopicPrompt(String topicPrompt) { this.topicPrompt = topicPrompt; }

    public String getNiche() { return niche; }
    public void setNiche(String niche) { this.niche = niche; }

    public AspectRatio getAspectRatio() { return aspectRatio; }
    public void setAspectRatio(AspectRatio aspectRatio) { this.aspectRatio = aspectRatio; }

    public PipelineStatus getStatus() { return status; }
    public void setStatus(PipelineStatus status) { this.status = status; }

    public boolean isAutoApprove() { return autoApprove; }
    public void setAutoApprove(boolean autoApprove) { this.autoApprove = autoApprove; }

    public String getResearchBriefJson() { return researchBriefJson; }
    public void setResearchBriefJson(String researchBriefJson) { this.researchBriefJson = researchBriefJson; }

    public String getStoryboardJson() { return storyboardJson; }
    public void setStoryboardJson(String storyboardJson) { this.storyboardJson = storyboardJson; }

    public Integer getCriticScore() { return criticScore; }
    public void setCriticScore(Integer criticScore) { this.criticScore = criticScore; }

    public String getCriticFeedback() { return criticFeedback; }
    public void setCriticFeedback(String criticFeedback) { this.criticFeedback = criticFeedback; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
