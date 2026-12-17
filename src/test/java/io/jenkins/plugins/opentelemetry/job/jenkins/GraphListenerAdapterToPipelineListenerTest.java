/*
 * Copyright The Original Author or Authors
 * SPDX-License-Identifier: Apache-2.0
 */

package io.jenkins.plugins.opentelemetry.job.jenkins;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.logging.Level;
import java.util.logging.Logger;
import org.jenkinsci.plugins.workflow.steps.Step;
import org.jenkinsci.plugins.workflow.steps.StepContext;
import org.junit.jupiter.api.Test;

class GraphListenerAdapterToPipelineListenerTest {
    @Test
    void skipsStepContextLookupsWhenFineLoggingIsOff() {
        Logger logger = Logger.getLogger(GraphListenerAdapterToPipelineListener.class.getName());
        Level previous = logger.getLevel();
        try {
            logger.setLevel(Level.INFO);
            StepContext context = mock(StepContext.class);
            new GraphListenerAdapterToPipelineListener().notifyOfNewStep(mock(Step.class), context);
            verifyNoInteractions(context);
        } finally {
            logger.setLevel(previous);
        }
    }
}
