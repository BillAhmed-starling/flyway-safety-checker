package com.flywaysafetychecker.analysis.checks;

import com.flywaysafetychecker.analysis.IssueType;
import com.flywaysafetychecker.analysis.SafetyCheck;
import com.flywaysafetychecker.analysis.SafetyIssue;
import com.flywaysafetychecker.analysis.Severity;
import com.flywaysafetychecker.api.dto.AnalysisRequest;
import com.flywaysafetychecker.service.StatisticsInjectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TableRewriteCheck implements SafetyCheck {

    private static final Logger log = LoggerFactory.getLogger(TableRewriteCheck.class);

    private static final Pattern ALTER_COLUMN_TYPE = Pattern.compile(
            "\\bALTER\\s+(?:COLUMN\\s+)?\\w+\\s+(?:SET\\s+DATA\\s+)?TYPE\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ADD_COLUMN_WITH_NON_CONSTANT_DEFAULT = Pattern.compile(
            "\\bADD\\s+(?:COLUMN\\s+)?\\w+\\s+\\w+.*?\\bDEFAULT\\s+(?!NULL\\b|\\d+\\b|'[^']*'\\b)(\\w+\\s*\\()",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ALTER_TABLE_NAME = Pattern.compile(
            "\\bALTER\\s+TABLE\\s+(?:IF\\s+EXISTS\\s+)?(?:\\w+\\.)?([\\w\"]+)",
            Pattern.CASE_INSENSITIVE);

    private final ThreadLocal<Map<String, Long>> preStateHolder = ThreadLocal.withInitial(HashMap::new);

    private final StatisticsInjectionService statisticsInjectionService;

    public TableRewriteCheck(StatisticsInjectionService statisticsInjectionService) {
        this.statisticsInjectionService = statisticsInjectionService;
    }

    public void capturePreState(String sql, Connection connection) {
        Map<String, Long> preState = new HashMap<>();
        String tableName = extractTableName(sql);

        if (tableName != null) {
            Long filenode = queryRelfilenode(connection, tableName);
            if (filenode != null) {
                preState.put(tableName.toLowerCase(), filenode);
                log.debug("Pre-DDL relfilenode for '{}': {}", tableName, filenode);
            }
        }

        preStateHolder.set(preState);
    }

    @Override
    public List<SafetyIssue> check(String sql, AnalysisRequest request, Connection connection) {
        List<SafetyIssue> issues = new ArrayList<>();
        Map<String, Long> preState = preStateHolder.get();

        try {
            for (Map.Entry<String, Long> entry : preState.entrySet()) {
                String tableName = entry.getKey();
                Long preDdlFilenode = entry.getValue();
                Long postDdlFilenode = queryRelfilenode(connection, tableName);

                if (postDdlFilenode != null && !postDdlFilenode.equals(preDdlFilenode)) {
                    long maxRows = getMaxRows();
                    Severity severity = maxRows >= 1_000_000 ? Severity.HIGH : Severity.MEDIUM;
                    issues.add(SafetyIssue.builder()
                            .type(IssueType.TABLE_REWRITE)
                            .severity(severity)
                            .message(String.format("DDL caused a table rewrite on '%s'", tableName))
                            .detail(String.format(
                                    "relfilenode changed from %d to %d, indicating the table was rewritten. " +
                                    "Estimated row count: %,d. Table rewrites acquire ACCESS EXCLUSIVE lock " +
                                    "and can take significant time on large tables.",
                                    preDdlFilenode, postDdlFilenode, maxRows))
                            .build());
                    return issues;
                }
            }

            if (preState.isEmpty()) {
                issues.addAll(staticHeuristicCheck(sql));
            }

        } finally {
            preStateHolder.remove();
        }

        return issues;
    }

    private List<SafetyIssue> staticHeuristicCheck(String sql) {
        List<SafetyIssue> issues = new ArrayList<>();
        long maxRows = getMaxRows();
        Severity severity = maxRows >= 1_000_000 ? Severity.HIGH : Severity.MEDIUM;

        if (ALTER_COLUMN_TYPE.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.TABLE_REWRITE)
                    .severity(severity)
                    .message("ALTER COLUMN TYPE may cause a table rewrite")
                    .detail(String.format(
                            "Estimated row count: %,d. Changing a column type typically rewrites the " +
                            "entire table unless the new type is binary-compatible (e.g., varchar → text).",
                            maxRows))
                    .build());
        }

        if (ADD_COLUMN_WITH_NON_CONSTANT_DEFAULT.matcher(sql).find()) {
            issues.add(SafetyIssue.builder()
                    .type(IssueType.TABLE_REWRITE)
                    .severity(severity)
                    .message("ADD COLUMN with non-constant DEFAULT may cause a table rewrite")
                    .detail(String.format(
                            "Estimated row count: %,d. Non-constant defaults (e.g., now()) require " +
                            "PostgreSQL to rewrite the table to populate existing rows.",
                            maxRows))
                    .build());
        }

        return issues;
    }

    private String extractTableName(String sql) {
        Matcher matcher = ALTER_TABLE_NAME.matcher(sql);
        if (matcher.find()) {
            return matcher.group(1).replace("\"", "");
        }
        return null;
    }

    private Long queryRelfilenode(Connection connection, String tableName) {
        String query = "SELECT relfilenode FROM pg_class WHERE relname = ? AND relkind = 'r'";
        try (PreparedStatement ps = connection.prepareStatement(query)) {
            ps.setString(1, tableName.toLowerCase());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            log.warn("Failed to query relfilenode for '{}': {}", tableName, e.getMessage());
        }
        return null;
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
