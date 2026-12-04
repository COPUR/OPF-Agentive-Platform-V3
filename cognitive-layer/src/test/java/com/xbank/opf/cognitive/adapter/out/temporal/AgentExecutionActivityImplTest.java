package com.xbank.opf.cognitive.adapter.out.temporal;

import com.xbank.opf.cognitive.adapter.out.llm.LlmClient;
import com.xbank.opf.cognitive.application.HarnessOrchestrator;
import com.xbank.opf.cognitive.domain.RequirementDocument;
import com.xbank.opf.cognitive.domain.StructuredTask;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgentExecutionActivityImplTest {

    @Test
    void parseRequirementsAndExecuteIsolatedTaskDelegateToOrchestratorAndLlmClient() {
        StructuredTask expectedTask = new StructuredTask(
                "task-1",
                "Validate TPP onboarding",
                "Check trade license",
                Map.of("tenant", "xbank"),
                1
        );
        LlmClient stubClient = new LlmClient() {
            @Override
            public List<StructuredTask> parseRequirementsToTasks(String rawPrdContent) {
                assertEquals("PRD content", rawPrdContent);
                return List.of(expectedTask);
            }

            @Override
            public String executeTask(StructuredTask task) {
                assertEquals(expectedTask, task);
                return "EXECUTED:" + task.taskId();
            }
        };

        HarnessOrchestrator orchestrator = new HarnessOrchestrator(stubClient);
        AgentExecutionActivityImpl activity = new AgentExecutionActivityImpl(orchestrator, stubClient);

        List<StructuredTask> tasks = activity.parseRequirements(
                new RequirementDocument("req-1", "PRD content", "jira")
        );
        assertEquals(List.of(expectedTask), tasks);
        assertEquals("EXECUTED:task-1", activity.executeIsolatedTask(expectedTask));
    }
}
