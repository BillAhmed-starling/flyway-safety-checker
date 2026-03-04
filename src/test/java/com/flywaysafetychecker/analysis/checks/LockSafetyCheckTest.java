package com.flywaysafetychecker.analysis.checks;

import com.flywaysafetychecker.analysis.IssueType;
import com.flywaysafetychecker.analysis.SafetyIssue;
import com.flywaysafetychecker.analysis.Severity;
import com.flywaysafetychecker.api.dto.AnalysisRequest;
import com.flywaysafetychecker.api.dto.TableStatDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LockSafetyCheckTest {

    private LockSafetyCheck check;

    @BeforeEach
    void setUp() {
        check = new LockSafetyCheck();
    }

    private AnalysisRequest requestWith(long nLiveTup) {
        TableStatDto stat = new TableStatDto();
        stat.setTableName("users");
        stat.setSchemaName("public");
        stat.setNLiveTup(nLiveTup);
        stat.setNDeadTup(0);

        AnalysisRequest request = new AnalysisRequest();
        request.setSql("placeholder");
        request.setTableStats(List.of(stat));
        return request;
    }

    @Test
    void alterTable_smallTable_producesLowSeverityLock() {
        AnalysisRequest request = requestWith(5_000);
        List<SafetyIssue> issues = check.check(
                "ALTER TABLE users ADD COLUMN email VARCHAR(255)", request, null);

        assertThat(issues).hasSize(1);
        SafetyIssue issue = issues.get(0);
        assertThat(issue.type()).isEqualTo(IssueType.LOCK);
        assertThat(issue.severity()).isEqualTo(Severity.LOW);
        assertThat(issue.message()).contains("ACCESS EXCLUSIVE");
    }

    @Test
    void alterTable_mediumTable_producesMediumSeverityLock() {
        AnalysisRequest request = requestWith(500_000);
        List<SafetyIssue> issues = check.check(
                "ALTER TABLE users ADD COLUMN email VARCHAR(255)", request, null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.MEDIUM);
    }

    @Test
    void alterTable_largeTable_producesHighSeverityLock() {
        AnalysisRequest request = requestWith(2_000_000);
        List<SafetyIssue> issues = check.check(
                "ALTER TABLE users ADD COLUMN email VARCHAR(255)", request, null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.HIGH);
    }

    @Test
    void createIndex_producesShareLock() {
        AnalysisRequest request = requestWith(100_000);
        List<SafetyIssue> issues = check.check(
                "CREATE INDEX idx_users_email ON users(email)", request, null);

        assertThat(issues).hasSize(1);
        SafetyIssue issue = issues.get(0);
        assertThat(issue.type()).isEqualTo(IssueType.LOCK);
        assertThat(issue.message()).contains("SHARE lock");
    }

    @Test
    void createIndexConcurrently_producesShareUpdateExclusiveLock_lowSeverity() {
        AnalysisRequest request = requestWith(2_000_000);
        List<SafetyIssue> issues = check.check(
                "CREATE INDEX CONCURRENTLY idx_users_email ON users(email)", request, null);

        assertThat(issues).hasSize(1);
        SafetyIssue issue = issues.get(0);
        assertThat(issue.type()).isEqualTo(IssueType.LOCK);
        assertThat(issue.severity()).isEqualTo(Severity.LOW);
        assertThat(issue.message()).contains("SHARE UPDATE EXCLUSIVE");
    }

    @Test
    void dropTable_producesCriticalLock() {
        AnalysisRequest request = requestWith(0);
        List<SafetyIssue> issues = check.check("DROP TABLE orders", request, null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.CRITICAL);
    }

    @Test
    void truncate_producesCriticalLock() {
        AnalysisRequest request = requestWith(0);
        List<SafetyIssue> issues = check.check("TRUNCATE TABLE orders", request, null);

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).severity()).isEqualTo(Severity.CRITICAL);
    }

    @Test
    void select_producesNoIssues() {
        AnalysisRequest request = requestWith(5_000);
        List<SafetyIssue> issues = check.check("SELECT * FROM users", request, null);

        assertThat(issues).isEmpty();
    }
}
