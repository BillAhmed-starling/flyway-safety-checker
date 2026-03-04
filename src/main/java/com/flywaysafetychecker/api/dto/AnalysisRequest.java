package com.flywaysafetychecker.api.dto;

import jakarta.validation.constraints.NotBlank;

public class AnalysisRequest {

    @NotBlank
    private String sql;

    public String getSql() { return sql; }
    public void setSql(String sql) { this.sql = sql; }
}
