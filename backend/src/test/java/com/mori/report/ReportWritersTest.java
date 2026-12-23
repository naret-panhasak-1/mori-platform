package com.mori.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mori.report.ReportDtos.Column;
import com.mori.report.ReportDtos.ReportTable;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;

class ReportWritersTest {

    private static ReportTable table() {
        List<Column> columns = List.of(new Column("name", "Outlet", "text"), new Column("orders", "Orders", "integer"),
                new Column("revenue", "Revenue", "money"), new Column("share", "Share", "percent"));
        List<List<Object>> rows = new ArrayList<>();
        rows.add(Arrays.asList("MORI BKK1", 4L, new BigDecimal("229.00"), new BigDecimal("82.1")));
        rows.add(Arrays.asList("=HYPERLINK(\"x\")", 2L, new BigDecimal("50.00"), null));
        rows.add(Arrays.asList("Cafe, \"Riverside\"", 0L, new BigDecimal("0.00"), new BigDecimal("0.0")));
        List<Object> totals = Arrays.asList("Total", 6L, new BigDecimal("279.00"), null);
        return new ReportTable("x", "Sales / by outlet", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 16), null,
                columns, rows, totals, List.of());
    }

    @Test
    void csvHasBomHeaderRowsAndTotals() {
        String csv = new String(CsvWriter.write(table()), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFOutlet,Orders,Revenue,Share\r\n"));
        assertTrue(csv.contains("MORI BKK1,4,229.00,82.1\r\n"));
        assertTrue(csv.endsWith("Total,6,279.00,\r\n"));
    }

    @Test
    void csvQuotesSpecialCharactersAndNeutralisesFormulas() {
        String csv = new String(CsvWriter.write(table()), StandardCharsets.UTF_8);
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\")\",2,50.00,\r\n"), csv);
        assertTrue(csv.contains("\"Cafe, \"\"Riverside\"\"\",0,0.00,0.0\r\n"), csv);
    }

    @Test
    void xlsxIsAZipOfTheExpectedPartsWithNumericCells() throws IOException {
        byte[] bytes = XlsxWriter.write(table());
        Map<String, String> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                parts.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            }
        }
        assertTrue(parts.keySet().containsAll(List.of("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml",
                "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml")), parts.keySet().toString());
        String sheet = parts.get("xl/worksheets/sheet1.xml");
        assertTrue(sheet.contains("<c r=\"B2\" s=\"3\"><v>4</v></c>"), sheet);
        assertTrue(sheet.contains("<c r=\"C2\" s=\"2\"><v>229.00</v></c>"), sheet);
        assertTrue(sheet.contains("&quot;x&quot;"), "quotes must be escaped");
        assertEquals("Sales   by outlet", XlsxWriter.sheetName("Sales / by outlet"));
        assertTrue(parts.get("xl/workbook.xml").contains("name=\"Sales   by outlet\""));
    }

    @Test
    void cellReferencesAndEscaping() {
        assertEquals("A1", XlsxWriter.ref(0, 1));
        assertEquals("Z9", XlsxWriter.ref(25, 9));
        assertEquals("AA10", XlsxWriter.ref(26, 10));
        assertEquals("a&lt;b&amp;c", XlsxWriter.escape("a<b&c\u0001"));
        assertEquals(31, XlsxWriter.sheetName("x".repeat(60)).length());
    }
}
