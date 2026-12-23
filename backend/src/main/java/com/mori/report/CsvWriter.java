package com.mori.report;

import com.mori.report.ReportDtos.Column;
import com.mori.report.ReportDtos.ReportTable;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Writes a report as CSV that opens correctly in Excel: UTF-8 with a byte-order mark (so Khmer text survives),
 * CRLF line ends, and text cells that could be read as a formula are neutralised.
 */
public final class CsvWriter {

    private static final String BOM = "\uFEFF";

    private CsvWriter() {
    }

    public static byte[] write(ReportTable table) {
        StringBuilder out = new StringBuilder(BOM);
        List<Column> columns = table.columns();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(text(columns.get(i).label()));
        }
        out.append("\r\n");
        for (List<Object> row : table.rows()) {
            appendRow(out, columns, row);
        }
        if (table.totals() != null) {
            appendRow(out, columns, table.totals());
        }
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static void appendRow(StringBuilder out, List<Column> columns, List<Object> row) {
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            Object value = i < row.size() ? row.get(i) : null;
            if (value == null) {
                continue;
            }
            if (value instanceof Number number) {
                out.append(number instanceof java.math.BigDecimal big ? big.toPlainString() : number.toString());
            } else {
                out.append(text(value.toString()));
            }
        }
        out.append("\r\n");
    }

    /** Quotes a text cell and stops spreadsheets from running it as a formula. */
    static String text(String raw) {
        String value = raw;
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) {
            value = "'" + value;
        }
        if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0 || !value.equals(raw)) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
