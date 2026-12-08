package com.draftflow.core.state;

import com.draftflow.core.model.PipelineStatus;

public class IllegalStateTransitionException extends RuntimeException {
    public IllegalStateTransitionException(PipelineStatus from, PipelineStatus to) {
        super("Illegal pipeline state transition from " + from + " to " + to);
    }
}
