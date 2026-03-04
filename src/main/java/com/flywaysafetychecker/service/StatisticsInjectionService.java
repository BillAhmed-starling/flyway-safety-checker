package com.flywaysafetychecker.service;

import com.flywaysafetychecker.api.dto.TableStatDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

@Service
public class StatisticsInjectionService {

    private static final Logger log = LoggerFactory.getLogger(StatisticsInjectionService.class);

    private final DatabaseContainerService containerService;

    private List<TableStatDto> storedStats = List.of();

    public StatisticsInjectionService(DatabaseContainerService containerService) {
        this.containerService = containerService;
    }

    public void storeStats(List<TableStatDto> stats) {
        this.storedStats = stats != null ? stats : List.of();
    }

    public List<TableStatDto> getStoredStats() {
        return storedStats;
    }

    public void injectStatistics() {
        if (storedStats == null || storedStats.isEmpty()) {
            return;
        }

        try (Connection conn = containerService.getSuperuserConnection()) {
            try (Statement stmt = conn.createStatement()) {
                stmt.execute("SET allow_system_table_mods = on");
            }
            for (TableStatDto stat : storedStats) {
                injectTableStats(conn, stat);
            }
        } catch (SQLException e) {
            log.warn("Failed to inject statistics: {}", e.getMessage());
        }
    }

    private void injectTableStats(Connection conn, TableStatDto stat) throws SQLException {
        long nLiveTup = stat.getNLiveTup();
        int relpages = (int) Math.max(1, nLiveTup / 100);

        String sql = "UPDATE pg_class SET reltuples = ?, relpages = ? " +
                     "WHERE relname = ? AND relkind = 'r'";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setFloat(1, (float) nLiveTup);
            ps.setInt(2, relpages);
            ps.setString(3, stat.getTableName());
            int updated = ps.executeUpdate();
            if (updated > 0) {
                log.debug("Injected stats for table {}: reltuples={}, relpages={}",
                        stat.getTableName(), nLiveTup, relpages);
            } else {
                log.warn("Table '{}' not found in pg_class — stats not injected", stat.getTableName());
            }
        }
    }
}
