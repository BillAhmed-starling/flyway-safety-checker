package com.flywaysafetychecker.api.dto;

public class TableStatDto {
    private String schemaName;
    private String tableName;
    private long nLiveTup;
    private long nDeadTup;

    public String getSchemaName() { return schemaName; }
    public void setSchemaName(String schemaName) { this.schemaName = schemaName; }

    public String getTableName() { return tableName; }
    public void setTableName(String tableName) { this.tableName = tableName; }

    public long getNLiveTup() { return nLiveTup; }
    public void setNLiveTup(long nLiveTup) { this.nLiveTup = nLiveTup; }

    public long getNDeadTup() { return nDeadTup; }
    public void setNDeadTup(long nDeadTup) { this.nDeadTup = nDeadTup; }
}
