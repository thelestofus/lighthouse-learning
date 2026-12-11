package com.lighthouse.learning.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lighthouse.learning.request.AbstractRequestIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlatformAccessIntegrationTest extends AbstractRequestIntegrationTest {

    @BeforeEach
    void importAccess() {
        importDataset("PLATFORM_ACCESS", true, List.of(
                row("AC1", "employee@example.invalid", "LinkedIn", "Active", "2027-01-31"),
                row("AC2", "other.employee@example.invalid", "Pluralsight", "Inactive", ""),
                row("AC3", "employee@example.invalid", "LinkedIn", "Active", "2027-01-31"),
                row("AC4", "nobody@example.invalid", "IFCAM", "Active", "2027-01-31"),
                row("AC5", "manager@example.invalid", "IFCAM", "Dormant", "")));
        awaitEvents(1);
    }

    @Test
    void importsOneRecordPerPersonAndPlatformAndSkipsUnknownPeopleAndStates() {
        assertThat(count("platform_access")).isEqualTo(2);
    }

    @Test
    void showsEachPlatformSeparatelyAndUnknownWhenThereIsNoRecord() throws Exception {
        mockMvc.perform(get("/api/learning/platform-access/mine").with(employee())).andExpect(status().isOk())
                .andExpect(jsonPath("$.platforms.length()").value(2))
                .andExpect(jsonPath("$.platforms[0].platform").value("LinkedIn"))
                .andExpect(jsonPath("$.platforms[0].state").value("ACTIVE"))
                .andExpect(jsonPath("$.platforms[0].renewalDate").value("2027-01-31"))
                .andExpect(jsonPath("$.platforms[1].platform").value("Pluralsight"))
                .andExpect(jsonPath("$.platforms[1].state").value("UNKNOWN"));
    }

    @Test
    void scopesTheTeamViewToDirectReportsAndTheFullViewToTraining() throws Exception {
        mockMvc.perform(get("/api/learning/platform-access/team").with(manager())).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].personId").value(EMPLOYEE.toString()));
        mockMvc.perform(get("/api/learning/platform-access").with(training())).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(7));
        mockMvc.perform(get("/api/learning/platform-access").with(employee())).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/learning/platform-access/mine")).andExpect(status().isUnauthorized());
    }

    private static Map<String, String> row(String id, String email, String platform, String state, String renewal) {
        return Map.of("AccessID", id, "EmployeeEmail", email, "Provider", platform, "State", state, "RenewalDate", renewal);
    }
}
