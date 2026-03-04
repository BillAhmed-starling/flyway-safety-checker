package com.flywaysafetychecker.analysis;

import com.flywaysafetychecker.api.dto.AnalysisRequest;

import java.sql.Connection;
import java.util.List;

public interface SafetyCheck {

    List<SafetyIssue> check(String sql, AnalysisRequest request, Connection connection);
}
