package com.draftflow.core.state;

import com.draftflow.core.model.PipelineStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PipelineStateMachineTest {

    private final PipelineStateMachine stateMachine = new PipelineStateMachine();

    @Test
    void allowsHappyPathTransitions() {
        assertThat(stateMachine.transition(PipelineStatus.CREATED, PipelineStatus.RESEARCHING))
                .isEqualTo(PipelineStatus.RESEARCHING);
        assertThat(stateMachine.transition(PipelineStatus.RESEARCHING, PipelineStatus.SCRIPTING))
                .isEqualTo(PipelineStatus.SCRIPTING);
        assertThat(stateMachine.transition(PipelineStatus.SCRIPTING, PipelineStatus.CRITIQUE))
                .isEqualTo(PipelineStatus.CRITIQUE);
        assertThat(stateMachine.transition(PipelineStatus.CRITIQUE, PipelineStatus.SCRIPTING))
                .isEqualTo(PipelineStatus.SCRIPTING);
        assertThat(stateMachine.transition(PipelineStatus.CRITIQUE, PipelineStatus.AWAITING_MEDIA))
                .isEqualTo(PipelineStatus.AWAITING_MEDIA);
        assertThat(stateMachine.transition(PipelineStatus.AWAITING_MEDIA, PipelineStatus.RENDERING))
                .isEqualTo(PipelineStatus.RENDERING);
        assertThat(stateMachine.transition(PipelineStatus.RENDERING, PipelineStatus.AWAITING_APPROVAL))
                .isEqualTo(PipelineStatus.AWAITING_APPROVAL);
        assertThat(stateMachine.transition(PipelineStatus.AWAITING_APPROVAL, PipelineStatus.READY_TO_PUBLISH))
                .isEqualTo(PipelineStatus.READY_TO_PUBLISH);
        assertThat(stateMachine.transition(PipelineStatus.READY_TO_PUBLISH, PipelineStatus.PUBLISHED))
                .isEqualTo(PipelineStatus.PUBLISHED);
    }

    @Test
    void rejectsIllegalTransition() {
        assertThatThrownBy(() -> stateMachine.transition(PipelineStatus.CREATED, PipelineStatus.PUBLISHED))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("CREATED")
                .hasMessageContaining("PUBLISHED");
    }
}
