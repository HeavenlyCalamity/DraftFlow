package com.draftflow.core.state;

import com.draftflow.core.model.PipelineStatus;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Enforces valid lifecycle transitions for a DraftFlow pipeline run.
 */
@Component
public class PipelineStateMachine {

    private static final Map<PipelineStatus, Set<PipelineStatus>> TRANSITIONS = new EnumMap<>(PipelineStatus.class);

    static {
        TRANSITIONS.put(PipelineStatus.CREATED, EnumSet.of(
                PipelineStatus.RESEARCHING, PipelineStatus.AWAITING_MEDIA, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.RESEARCHING, EnumSet.of(
                PipelineStatus.SCRIPTING, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.SCRIPTING, EnumSet.of(
                PipelineStatus.CRITIQUE, PipelineStatus.AWAITING_MEDIA, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.CRITIQUE, EnumSet.of(
                PipelineStatus.SCRIPTING, PipelineStatus.AWAITING_MEDIA, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.AWAITING_MEDIA, EnumSet.of(
                PipelineStatus.RENDERING, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.RENDERING, EnumSet.of(
                PipelineStatus.AWAITING_APPROVAL, PipelineStatus.READY_TO_PUBLISH,
                PipelineStatus.AWAITING_MEDIA, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.AWAITING_APPROVAL, EnumSet.of(
                PipelineStatus.READY_TO_PUBLISH, PipelineStatus.SCRIPTING, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.READY_TO_PUBLISH, EnumSet.of(
                PipelineStatus.PUBLISHED, PipelineStatus.FAILED));
        TRANSITIONS.put(PipelineStatus.FAILED, EnumSet.of(
                PipelineStatus.CREATED, PipelineStatus.RESEARCHING,
                PipelineStatus.SCRIPTING, PipelineStatus.AWAITING_MEDIA));
        TRANSITIONS.put(PipelineStatus.PUBLISHED, EnumSet.noneOf(PipelineStatus.class));
    }

    public boolean canTransition(PipelineStatus from, PipelineStatus to) {
        return TRANSITIONS.getOrDefault(from, EnumSet.noneOf(PipelineStatus.class)).contains(to);
    }

    public PipelineStatus transition(PipelineStatus from, PipelineStatus to) {
        if (!canTransition(from, to)) {
            throw new IllegalStateTransitionException(from, to);
        }
        return to;
    }
}
