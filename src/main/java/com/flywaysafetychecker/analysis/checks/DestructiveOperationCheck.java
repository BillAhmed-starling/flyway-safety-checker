package com.flywaysafetychecker.analysis.checks;

import com.flywaysafetychecker.analysis.IssueType;
import com.flywaysafetychecker.analysis.SafetyCheck;
import com.flywaysafetychecker.analysis.SafetyIssue;
import com.flywaysafetychecker.analysis.Severity;
import com.flywaysafetychecker.api.dto.AnalysisRequest;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class DestructiveOperationCheck implements SafetyCheck {

    private static final Pattern DROP_TABLE = Pattern.compile(
            "\\bDROP\\s+TABLE\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DROP_COLUMN = Pattern.compile(
            "\\bDROP\\s+COLUMN\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRUNCATE = Pattern.compile(
            "\\bTRUNCATE\\b", Pattern.CASE_INSENSITIVE);

    @Override
    public List<SafetyIssue> check(String sql, AnalysisRequest request, Connection connection) {
        List<SafetyIssue> issues = new ArrayList<>();

        if (DROP_TABLE.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.DESTRUCTIVE)
                    .severity(Severity.CRITICAL)
                    .message("DROP TABLE permanently removes the table and all its data")
                    .detail("This operation is irreversible without a backup. Ensure all dependent " +
                            "objects and application code have been updated before proceeding.")
                    .build());
        }

        if (DROP_COLUMN.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.DESTRUCTIVE)
                    .severity(Severity.HIGH)
                    .message("DROP COLUMN permanently removes the column and its data")
                    .detail("This operation is irreversible. Ensure no application code reads this " +
                            "column before executing. Consider a multi-step deployment: first remove " +
                            "application references, then drop the column.")
                    .build());
        }

        if (TRUNCATE.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.DESTRUCTIVE)
                    .severity(Severity.CRITICAL)
                    .message("TRUNCATE permanently removes all rows from the table")
                    .detail("This operation cannot be easily undone in production. Ensure this is " +
                            "intentional and that no application depends on the removed data.")
                    .build());
        }

        return issues;
    }
}
