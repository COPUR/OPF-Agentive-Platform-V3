package com.xbank.opf.patterns.fte.workflow;

import com.xbank.opf.patterns.fte.AgentFteRole;
import com.xbank.opf.patterns.fte.FteHarnessCoordinator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SdlcArchitectureActivitiesImplTest {

    @Test
    void routesIngestionTopologyAndComplianceActivitiesToExpectedRoles() {
        List<AgentFteRole> roles = new ArrayList<>();
        FteHarnessCoordinator coordinator = new FteHarnessCoordinator(null, null, null, null, null) {
            @Override
            public String dispatchTask(AgentFteRole role, String taskPrompt) {
                roles.add(role);
                return role.name() + "_DONE";
            }
        };

        SdlcArchitectureActivitiesImpl activities = new SdlcArchitectureActivitiesImpl(coordinator);
        assertEquals("AUTONOMOUS_INGESTION_DONE", activities.executeIngestion("OPF-4"));
        assertEquals("TOPOLOGY_SYNTHESIS_DONE", activities.executeTopology("ingested"));
        assertEquals("COMPLIANCE_VALIDATION_DONE", activities.executeCompliance("lld"));
        assertEquals(
                List.of(
                        AgentFteRole.AUTONOMOUS_INGESTION,
                        AgentFteRole.TOPOLOGY_SYNTHESIS,
                        AgentFteRole.COMPLIANCE_VALIDATION
                ),
                roles
        );
    }
}
