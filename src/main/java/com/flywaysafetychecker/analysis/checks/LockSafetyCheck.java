package com.flywaysafetychecker.analysis.checks;

import com.flywaysafetychecker.analysis.IssueType;
import com.flywaysafetychecker.analysis.SafetyCheck;
import com.flywaysafetychecker.analysis.SafetyIssue;
import com.flywaysafetychecker.analysis.Severity;
import com.flywaysafetychecker.api.dto.AnalysisRequest;
import com.flywaysafetychecker.service.StatisticsInjectionService;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
public class LockSafetyCheck implements SafetyCheck {

    private static final Pattern ALTER_TABLE = Pattern.compile(
            "\\bALTER\\s+TABLE\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern CREATE_INDEX_CONCURRENTLY = Pattern.compile(
            "\\bCREATE\\s+(?:UNIQUE\\s+)?INDEX\\s+CONCURRENTLY\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern CREATE_INDEX = Pattern.compile(
            "\\bCREATE\\s+(?:UNIQUE\\s+)?INDEX\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DROP_TABLE = Pattern.compile(
            "\\bDROP\\s+TABLE\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRUNCATE = Pattern.compile(
            "\\bTRUNCATE\\b", Pattern.CASE_INSENSITIVE);

    private final StatisticsInjectionService statisticsInjectionService;

    public LockSafetyCheck(StatisticsInjectionService statisticsInjectionService) {
        this.statisticsInjectionService = statisticsInjectionService;
    }

    @Override
    public List<SafetyIssue> check(String sql, AnalysisRequest request, Connection connection) {
        List<SafetyIssue> issues = new ArrayList<>();
        String upperSql = sql.toUpperCase(Locale.ROOT);

        long maxRows = getMaxRows();

        if (ALTER_TABLE.matcher(sql).find()) {
            Severity severity = rowCountSeverity(maxRows);
            issues.add(SafetyIssue.builder()
                    .type(IssueType.LOCK)
                    .severity(severity)
                    .message("ALTER TABLE acquires ACCESS EXCLUSIVE lock")
                    .detail(String.format(
                            "ACCESS EXCLUSIVE lock blocks all concurrent reads and writes. " +
                            "Estimated row count: %,d. Severity: %s (< 10k = LOW, < 1M = MEDIUM, >= 1M = HIGH).",
                            maxRows, severity))
                    .build());
        } else if (CREATE_INDEX_CONCURRENTLY.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.LOCK)
                    .severity(Severity.LOW)
                    .message("CREATE INDEX CONCURRENTLY acquires SHARE UPDATE EXCLUSIVE lock")
                    .detail("SHARE UPDATE EXCLUSIVE lock allows concurrent reads and DML. " +
                            "Note: CONCURRENTLY cannot run inside a transaction block.")
                    .build());
        } else if (CREATE_INDEX.matcher(sql).find()) {
            Severity severity = rowCountSeverity(maxRows);
            issues.add(SafetyIssue.builder()
                    .type(IssueType.LOCK)
                    .severity(severity)
                    .message("CREATE INDEX acquires SHARE lock")
                    .detail(String.format(
                            "SHARE lock blocks concurrent writes but allows reads. " +
                            "Estimated row count: %,d. Consider CREATE INDEX CONCURRENTLY to avoid write blocking.",
                            maxRows))
                    .build());
        } else if (DROP_TABLE.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.LOCK)
                    .severity(Severity.CRITICAL)
                    .message("DROP TABLE acquires ACCESS EXCLUSIVE lock")
                    .detail("ACCESS EXCLUSIVE lock blocks all concurrent access to the table.")
                    .build());
        } else if (TRUNCATE.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.LOCK)
                    .severity(Severity.CRITICAL)
                    .message("TRUNCATE acquires ACCESS EXCLUSIVE lock")
                    .detail("ACCESS EXCLUSIVE lock blocks all concurrent access to the table.")
                    .build());
        }

        return issues;
    }

    private long getMaxRows() {
        var stats = statisticsInjectionService.getStoredStats();
        if (stats == null || stats.isEmpty()) {
            return 0;
        }
        return stats.stream()
                .mapToLong(s -> s.getNLiveTup())
                .max()
                .orElse(0);
    }

    private Severity rowCountSeverity(long rows) {
        if (rows < 10_000) {
            return Severity.LOW;
        } else if (rows < 1_000_000) {
            return Severity.MEDIUM;
        } else {
            return Severity.HIGH;
        }
    }
}
