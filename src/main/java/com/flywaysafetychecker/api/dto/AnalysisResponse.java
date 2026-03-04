package com.flywaysafetychecker.api.dto;

import java.util.List;

public record AnalysisResponse(boolean appliedSuccessfully, boolean safe, List<SafetyIssueDto> issues) {

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private boolean appliedSuccessfully;
        private boolean safe;
        private List<SafetyIssueDto> issues;

        public Builder appliedSuccessfully(boolean v) { this.appliedSuccessfully = v; return this; }
        public Builder safe(boolean v) { this.safe = v; return this; }
        public Builder issues(List<SafetyIssueDto> v) { this.issues = v; return this; }

        public AnalysisResponse build() {
            return new AnalysisResponse(appliedSuccessfully, safe, issues);
        }
    }
}
