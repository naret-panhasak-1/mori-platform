package com.mori.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportPeriodTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 16); // a Monday

    @Test
    void defaultsToTheLast30DaysGroupedByDay() {
        ReportPeriod p = ReportPeriod.of(null, null, null, TODAY);
        assertEquals(LocalDate.of(2026, 10, 18), p.from());
        assertEquals(TODAY, p.to());
        assertEquals(Granularity.DAY, p.granularity());
        assertEquals(30, p.buckets().size());
    }

    @Test
    void rejectsBackwardsAndTooLongRanges() {
        assertThrows(IllegalArgumentException.class,
                () -> ReportPeriod.of(TODAY, TODAY.minusDays(1), Granularity.DAY, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> ReportPeriod.of(TODAY.minusDays(400), TODAY, Granularity.DAY, TODAY));
        assertThrows(IllegalArgumentException.class,
                () -> ReportPeriod.of(TODAY.minusDays(1200), TODAY, Granularity.MONTH, TODAY));
        // The same 400 days are fine when grouped by week.
        assertEquals(58, ReportPeriod.of(TODAY.minusDays(399), TODAY, Granularity.WEEK, TODAY).buckets().size());
    }

    @Test
    void weeksStartOnMonday() {
        ReportPeriod p = ReportPeriod.of(LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 24), Granularity.WEEK, TODAY);
        assertEquals(List.of(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 23)),
                p.buckets());
        assertEquals(LocalDate.of(2026, 11, 9), p.bucketStart(LocalDate.of(2026, 11, 15)));
    }

    @Test
    void monthsAndYearsStartOnTheFirst() {
        ReportPeriod months = ReportPeriod.of(LocalDate.of(2026, 9, 20), LocalDate.of(2026, 11, 2), Granularity.MONTH, TODAY);
        assertEquals(List.of(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1)),
                months.buckets());
        ReportPeriod years = ReportPeriod.of(LocalDate.of(2025, 6, 1), LocalDate.of(2026, 3, 1), Granularity.YEAR, TODAY);
        assertEquals(List.of(LocalDate.of(2025, 1, 1), LocalDate.of(2026, 1, 1)), years.buckets());
    }

    @Test
    void boundsUseTheCambodiaTimeZone() {
        ReportPeriod p = ReportPeriod.of(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 1), Granularity.DAY, TODAY);
        // Midnight in Phnom Penh (UTC+7) is 17:00 UTC the evening before.
        assertEquals(Instant.parse("2026-10-31T17:00:00Z"), p.start());
        assertEquals(Instant.parse("2026-11-01T17:00:00Z"), p.endExclusive());
    }

    @Test
    void bucketSqlUsesOnlyFixedValues() {
        ReportPeriod p = ReportPeriod.of(null, null, Granularity.MONTH, TODAY);
        assertEquals("date_trunc('month', o.paid_at at time zone 'Asia/Phnom_Penh')::date", p.bucketSql("o.paid_at"));
        assertTrue(p.bucketSql("x").startsWith("date_trunc('month'"));
    }
}
