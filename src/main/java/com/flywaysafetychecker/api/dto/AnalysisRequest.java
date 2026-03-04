package com.flywaysafetychecker.api.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public class AnalysisRequest {

    @NotBlank
    private String sql;

    private List<TableStatDto> tableStats;

    public String getSql() { return sql; }
    public void setSql(String sql) { this.sql = sql; }

    public List<TableStatDto> getTableStats() { return tableStats; }
    public void setTableStats(List<TableStatDto> tableStats) { this.tableStats = tableStats; }
}
