package com.flywaysafetychecker.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flywaysafetychecker.analysis.IssueType;
import com.flywaysafetychecker.analysis.Severity;
import com.flywaysafetychecker.api.dto.AnalysisRequest;
import com.flywaysafetychecker.api.dto.AnalysisResponse;
import com.flywaysafetychecker.api.dto.TableStatDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class AnalysisControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void alterTable_largeTable_notSafe() throws Exception {
        uploadStats("users", 2_000_000);
        AnalysisResponse response = postAnalysis(buildRequest(
                "ALTER TABLE users ADD COLUMN email VARCHAR(255) NOT NULL;"));

        assertThat(response.safe()).isFalse();
        assertThat(response.issues()).anyMatch(i ->
                i.severity() == Severity.HIGH || i.severity() == Severity.CRITICAL);
    }

    @Test
    void alterTable_smallTable_safe() throws Exception {
        uploadStats("users", 5_000);
        AnalysisResponse response = postAnalysis(buildRequest(
                "ALTER TABLE users ADD COLUMN phone VARCHAR(20);"));

        assertThat(response.safe()).isTrue();
        assertThat(response.issues()).allMatch(i ->
                i.severity() == Severity.LOW || i.severity() == Severity.MEDIUM);
    }

    @Test
    void dropTable_critical_notSafe() throws Exception {
        uploadStats("orders", 0);
        AnalysisResponse response = postAnalysis(buildRequest("DROP TABLE orders;"));

        assertThat(response.safe()).isFalse();
        assertThat(response.issues()).anyMatch(i -> i.type() == IssueType.DESTRUCTIVE);
        assertThat(response.issues()).anyMatch(i -> i.severity() == Severity.CRITICAL);
    }

    @Test
    void createIndexConcurrently_appliedSuccessfullyFalse_butStillAnalysed() throws Exception {
        uploadStats("users", 100_000);
        AnalysisResponse response = postAnalysis(buildRequest(
                "CREATE INDEX CONCURRENTLY idx_users_phone ON users(username);"));

        assertThat(response.appliedSuccessfully()).isFalse();
        assertThat(response.issues()).anyMatch(i -> i.type() == IssueType.LOCK);
    }

    @Test
    void missingRequestBody_returns400() throws Exception {
        mockMvc.perform(post("/api/analysis")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    // --- helpers ---

    private void uploadStats(String tableName, long nLiveTup) throws Exception {
        TableStatDto stat = new TableStatDto();
        stat.setSchemaName("public");
        stat.setTableName(tableName);
        stat.setNLiveTup(nLiveTup);
        stat.setNDeadTup(0);

        String body = objectMapper.writeValueAsString(Map.of("tableStats", List.of(stat)));
        mockMvc.perform(post("/api/stats")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isNoContent());
    }

    private AnalysisRequest buildRequest(String sql) {
        AnalysisRequest request = new AnalysisRequest();
        request.setSql(sql);
        return request;
    }

    private AnalysisResponse postAnalysis(AnalysisRequest request) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/analysis")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn();

        return objectMapper.readValue(
                result.getResponse().getContentAsString(),
                AnalysisResponse.class
        );
    }
}
