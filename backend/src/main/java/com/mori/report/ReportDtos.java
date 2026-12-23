package com.mori.report;

import java.time.LocalDate;
import java.util.List;

public final class ReportDtos {

    private ReportDtos() {
    }

    /** type is one of: date, text, integer, money, percent. It tells the client how to show the value. */
    public record Column(String key, String label, String type) {
    }

    /** A headline figure shown above a report. */
    public record Metric(String label, Object value, String type) {
    }

    /**
     * A report as a table. Every row has one value per column, in column order. totals (when present) lines up
     * with the columns too, with null where a total makes no sense.
     */
    public record ReportTable(String key, String title, LocalDate from, LocalDate to, String granularity,
                              List<Column> columns, List<List<Object>> rows, List<Object> totals,
                              List<Metric> summary) {
    }
}
