package com.mori.report;

/** How a report groups time. The SQL unit is fixed here, so it can never come from user input. */
public enum Granularity {
    DAY("day"), WEEK("week"), MONTH("month"), YEAR("year");

    private final String sqlUnit;

    Granularity(String sqlUnit) {
        this.sqlUnit = sqlUnit;
    }

    public String sqlUnit() {
        return sqlUnit;
    }
}
