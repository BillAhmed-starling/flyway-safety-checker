package com.flywaysafetychecker.analysis;

public record SafetyIssue(IssueType type, Severity severity, String message, String detail) {

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private IssueType type;
        private Severity severity;
        private String message;
        private String detail;

        public Builder type(IssueType type) { this.type = type; return this; }
        public Builder severity(Severity severity) { this.severity = severity; return this; }
        public Builder message(String message) { this.message = message; return this; }
        public Builder detail(String detail) { this.detail = detail; return this; }

        public SafetyIssue build() {
            return new SafetyIssue(type, severity, message, detail);
        }
    }
}
