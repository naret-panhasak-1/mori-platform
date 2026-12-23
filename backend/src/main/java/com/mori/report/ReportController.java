package com.mori.report;

import com.mori.common.AppException;
import com.mori.report.ReportDtos.ReportTable;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Back-office reports and their CSV / Excel exports. */
@RestController
@RequestMapping("/api/v1/admin/reports")
@PreAuthorize("hasAuthority('PERM_VIEW_REPORTS')")
public class ReportController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/{key}")
    public ReportTable report(@PathVariable String key,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                              @RequestParam(required = false) Granularity granularity,
                              @RequestParam(required = false) UUID outletId) {
        return reports.build(key, period(from, to, granularity), outletId);
    }

    @GetMapping("/{key}/export")
    public ResponseEntity<byte[]> export(@PathVariable String key,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                         @RequestParam(required = false) Granularity granularity,
                                         @RequestParam(required = false) UUID outletId,
                                         @RequestParam(defaultValue = "csv") String format) {
        ReportTable table = reports.build(key, period(from, to, granularity), outletId);
        boolean xlsx = "xlsx".equalsIgnoreCase(format);
        if (!xlsx && !"csv".equalsIgnoreCase(format)) {
            throw AppException.badRequest("INVALID_FORMAT", "Format must be csv or xlsx");
        }
        byte[] body = xlsx ? XlsxWriter.write(table) : CsvWriter.write(table);
        String filename = "mori-" + key + "-" + table.from() + "_" + table.to() + (xlsx ? ".xlsx" : ".csv");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .contentType(xlsx ? XLSX : MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }

    private static ReportPeriod period(LocalDate from, LocalDate to, Granularity granularity) {
        try {
            return ReportPeriod.of(from, to, granularity, LocalDate.now(ReportPeriod.ZONE));
        } catch (IllegalArgumentException e) {
            throw AppException.badRequest("INVALID_REPORT_RANGE", e.getMessage());
        }
    }
}
