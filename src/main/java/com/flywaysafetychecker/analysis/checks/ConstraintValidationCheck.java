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
import java.util.regex.Pattern;

@Component
public class ConstraintValidationCheck implements SafetyCheck {

    // ADD CONSTRAINT ... CHECK without NOT VALID
    private static final Pattern ADD_CHECK_CONSTRAINT = Pattern.compile(
            "\\bADD\\s+CONSTRAINT\\b.*?\\bCHECK\\b", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern NOT_VALID = Pattern.compile(
            "\\bNOT\\s+VALID\\b", Pattern.CASE_INSENSITIVE);

    // ADD COLUMN ... NOT NULL without a DEFAULT
    private static final Pattern ADD_COLUMN_NOT_NULL = Pattern.compile(
            "\\bADD\\s+(?:COLUMN\\s+)?\\w+\\s+\\w+.*?\\bNOT\\s+NULL\\b", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern HAS_DEFAULT = Pattern.compile(
            "\\bDEFAULT\\b", Pattern.CASE_INSENSITIVE);

    private final StatisticsInjectionService statisticsInjectionService;

    public ConstraintValidationCheck(StatisticsInjectionService statisticsInjectionService) {
        this.statisticsInjectionService = statisticsInjectionService;
    }

    @Override
    public List<SafetyIssue> check(String sql, AnalysisRequest request, Connection connection) {
        List<SafetyIssue> issues = new ArrayList<>();

        long maxRows = getMaxRows();

        // Check for ADD CONSTRAINT CHECK without NOT VALID
        if (ADD_CHECK_CONSTRAINT.matcher(sql).find() && !NOT_VALID.matcher(sql).find()) {
            Severity severity = maxRows >= 1_000_000 ? Severity.HIGH : Severity.MEDIUM;
            issues.add(SafetyIssue.builder()
                    .type(IssueType.CONSTRAINT_VALIDATION)
                    .severity(severity)
                    .message("ADD CONSTRAINT CHECK will perform a full table scan to validate existing rows")
                    .detail(String.format(
                            "Estimated row count: %,d. Consider using NOT VALID to skip validation of " +
                            "existing rows, then validate separately with VALIDATE CONSTRAINT during a " +
                            "maintenance window.", maxRows))
                    .build());
        }

        // Check for ADD COLUMN NOT NULL without DEFAULT
        if (ADD_COLUMN_NOT_NULL.matcher(sql).find() && !HAS_DEFAULT.matcher(sql).find()) {
            Severity severity = maxRows >= 1_000_000 ? Severity.HIGH : Severity.MEDIUM;
            issues.add(SafetyIssue.builder()
                    .type(IssueType.CONSTRAINT_VALIDATION)
                    .severity(severity)
                    .message("ADD COLUMN NOT NULL without DEFAULT requires a full table scan")
                    .detail(String.format(
                            "Estimated row count: %,d. PostgreSQL must verify all existing rows satisfy " +
                            "the NOT NULL constraint. Consider adding a DEFAULT value or performing " +
                            "the operation in multiple steps: add nullable column, backfill, then add constraint.",
                            maxRows))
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
}
