package com.flywaysafetychecker.analysis.checks;

import com.flywaysafetychecker.analysis.IssueType;
import com.flywaysafetychecker.analysis.SafetyIssue;
import com.flywaysafetychecker.analysis.Severity;
import com.flywaysafetychecker.api.dto.AnalysisRequest;
import com.flywaysafetychecker.api.dto.TableStatDto;
import com.flywaysafetychecker.service.StatisticsInjectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LockSafetyCheckTest {

    private LockSafetyCheck check;
    private StatisticsInjectionService statisticsInjectionService;

    @BeforeEach
    void setUp() {
        statisticsInjectionService = mock(StatisticsInjectionService.class);
        check = new LockSafetyCheck(statisticsInjectionService);
    }

    private void givenStoredStats(long nLiveTup) {
        TableStatDto stat = new TableStatDto();
        stat.setTableName("users");
        stat.setSchemaName("public");
        stat.setNLiveTup(nLiveTup);
        stat.setNDeadTup(0);
        when(statisticsInjectionService.getStoredStats()).thenReturn(List.of(stat));
    }

    private AnalysisRequest sqlOnlyRequest() {
        AnalysisRequest request = new AnalysisRequest();
        request.setSql("placeholder");
        return request;
    }

    @Test
    void alterTable_smallTable_producesLowSeverityLock() {
        givenStoredStats(5_000);
        List<SafetyIssue> issues = check.check(
                "ALTER TABLE users ADD COLUMN email VARCHAR(255)", sqlOnlyRequest(), null);

        assertThat(issues).hasSize(1);
        SafetyIssue issue = issues.get(0);
        assertThat(issue.type()).isEqualTo(IssueType.LOCK);
        assertThat(issue.severity()).isEqualTo(Severity.LOW);
        assertThat(issue.message()).contains("ACCESS EXCLUSIVE");
    }

    @Test
    void alterTable_mediumTable_producesMediumSeverityLock() {
        givenStoredStats(500_000);
        List<SafetyIssue> issues = check.check(
                "ALTER TABLE users ADD COLUMN email VARCHAR(255)", sqlOnlyRequest(), null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.MEDIUM);
    }

    @Test
    void alterTable_largeTable_producesHighSeverityLock() {
        givenStoredStats(2_000_000);
        List<SafetyIssue> issues = check.check(
                "ALTER TABLE users ADD COLUMN email VARCHAR(255)", sqlOnlyRequest(), null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void createIndex_producesShareLock() {
        givenStoredStats(100_000);
        List<SafetyIssue> issues = check.check(
                "CREATE INDEX idx_users_email ON users(email)", sqlOnlyRequest(), null);

        assertThat(issues).hasSize(1);
        SafetyIssue issue = issues.get(0);
        assertThat(issue.type()).isEqualTo(IssueType.LOCK);
        assertThat(issue.message()).contains("SHARE lock");
    }

    @Test
    void createIndexConcurrently_producesShareUpdateExclusiveLock_lowSeverity() {
        givenStoredStats(2_000_000);
        List<SafetyIssue> issues = check.check(
                "CREATE INDEX CONCURRENTLY idx_users_email ON users(email)", sqlOnlyRequest(), null);

        assertThat(issues).hasSize(1);
        SafetyIssue issue = issues.get(0);
        assertThat(issue.type()).isEqualTo(IssueType.LOCK);
        assertThat(issue.severity()).isEqualTo(Severity.LOW);
        assertThat(issue.message()).contains("SHARE UPDATE EXCLUSIVE");
    }

    @Test
    void dropTable_producesCriticalLock() {
        givenStoredStats(0);
        List<SafetyIssue> issues = check.check("DROP TABLE orders", sqlOnlyRequest(), null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.CRITICAL);
    }

    @Test
    void truncate_producesCriticalLock() {
        givenStoredStats(0);
        List<SafetyIssue> issues = check.check("TRUNCATE TABLE orders", sqlOnlyRequest(), null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.CRITICAL);
    }

    @Test
    void select_producesNoIssues() {
        givenStoredStats(5_000);
        List<SafetyIssue> issues = check.check("SELECT * FROM users", sqlOnlyRequest(), null);

        assertThat(issues).isEmpty();
    }
}
