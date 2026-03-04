package com.flywaysafetychecker.service;

import com.flywaysafetychecker.analysis.SafetyCheck;
import com.flywaysafetychecker.analysis.SafetyIssue;
import com.flywaysafetychecker.analysis.Severity;
import com.flywaysafetychecker.analysis.checks.TableRewriteCheck;
import com.flywaysafetychecker.api.dto.AnalysisRequest;
import com.flywaysafetychecker.api.dto.AnalysisResponse;
import com.flywaysafetychecker.api.dto.SafetyIssueDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);
    private static final Set<Severity> UNSAFE_SEVERITIES = Set.of(Severity.HIGH, Severity.CRITICAL);

    private final DatabaseContainerService containerService;
    private final MigrationService migrationService;
    private final StatisticsInjectionService statisticsInjectionService;
    private final TableRewriteCheck tableRewriteCheck;
    private final List<SafetyCheck> safetyChecks;

    public AnalysisService(DatabaseContainerService containerService,
                           MigrationService migrationService,
                           StatisticsInjectionService statisticsInjectionService,
                           TableRewriteCheck tableRewriteCheck,
                           List<SafetyCheck> safetyChecks) {
        this.containerService = containerService;
        this.migrationService = migrationService;
        this.statisticsInjectionService = statisticsInjectionService;
        this.tableRewriteCheck = tableRewriteCheck;
        this.safetyChecks = safetyChecks;
    }

    public synchronized AnalysisResponse analyse(AnalysisRequest request) {
        String sql = request.getSql().trim();
        List<SafetyIssue> issues = new ArrayList<>();
        boolean appliedSuccessfully = false;

        statisticsInjectionService.injectStatistics(request.getTableStats());

        try (Connection conn = containerService.getConnection()) {
            conn.setAutoCommit(false);

            tableRewriteCheck.capturePreState(sql, conn);

            try (Statement stmt = conn.createStatement()) {
                stmt.execute(sql);
                appliedSuccessfully = true;
            } catch (SQLException e) {
                log.warn("DDL execution failed: {}", e.getMessage());
            }

            for (SafetyCheck check : safetyChecks) {
                try {
                    issues.addAll(check.check(sql, request, conn));
                } catch (Exception e) {
                    log.warn("Safety check {} threw an exception: {}",
                            check.getClass().getSimpleName(), e.getMessage());
                }
            }

            conn.rollback();

        } catch (SQLException e) {
            log.error("Unexpected error during analysis", e);
        } finally {
            try {
                migrationService.resetSchema();
            } catch (Exception e) {
                log.error("Failed to reset schema after analysis", e);
            }
        }

        boolean safe = issues.stream()
                .noneMatch(issue -> UNSAFE_SEVERITIES.contains(issue.severity()));

        List<SafetyIssueDto> issueDtos = issues.stream()
                .map(issue -> SafetyIssueDto.builder()
                        .type(issue.type())
                        .severity(issue.severity())
                        .message(issue.message())
                        .detail(issue.detail())
                        .build())
                .toList();

        return AnalysisResponse.builder()
                .appliedSuccessfully(appliedSuccessfully)
                .safe(safe)
                .issues(issueDtos)
                .build();
    }
}
