package com.mori.report;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;

/**
 * The date range and time grouping of a report. Dates are calendar days in the business time zone
 * (Cambodia); {@code from} and {@code to} are both included. Weeks start on Monday, as in PostgreSQL.
 */
public record ReportPeriod(LocalDate from, LocalDate to, Granularity granularity) {

    public static final ZoneId ZONE = ZoneId.of("Asia/Phnom_Penh");
    static final int MAX_DAYS = 1100;
    static final int MAX_DAILY_DAYS = 366;

    /**
     * Fills in defaults (the last 30 days, grouped by day) and checks the range.
     *
     * @throws IllegalArgumentException with a message an admin can act on
     */
    public static ReportPeriod of(LocalDate from, LocalDate to, Granularity granularity, LocalDate today) {
        LocalDate end = to == null ? today : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        Granularity unit = granularity == null ? Granularity.DAY : granularity;
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("The end date is before the start date");
        }
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > MAX_DAYS) {
            throw new IllegalArgumentException("Choose a range of at most " + MAX_DAYS + " days");
        }
        if (unit == Granularity.DAY && days > MAX_DAILY_DAYS) {
            throw new IllegalArgumentException("Daily reports cover at most " + MAX_DAILY_DAYS
                    + " days. Group by week, month or year for longer ranges.");
        }
        return new ReportPeriod(start, end, unit);
    }

    /** First instant of {@code from} in the business time zone. */
    public Instant start() {
        return from.atStartOfDay(ZONE).toInstant();
    }

    /** First instant after {@code to}; use as an exclusive upper bound. */
    public Instant endExclusive() {
        return to.plusDays(1).atStartOfDay(ZONE).toInstant();
    }

    /** The start date of the group a day falls into. */
    public LocalDate bucketStart(LocalDate day) {
        return switch (granularity) {
            case DAY -> day;
            case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTH -> day.withDayOfMonth(1);
            case YEAR -> day.withDayOfYear(1);
        };
    }

    /** Every group the range touches, in order, so reports can show zero for quiet periods. */
    public List<LocalDate> buckets() {
        List<LocalDate> result = new ArrayList<>();
        LocalDate current = bucketStart(from);
        while (!current.isAfter(to)) {
            result.add(current);
            current = switch (granularity) {
                case DAY -> current.plusDays(1);
                case WEEK -> current.plusWeeks(1);
                case MONTH -> current.plusMonths(1);
                case YEAR -> current.plusYears(1);
            };
        }
        return result;
    }

    /** SQL expression turning a timestamp column into the start date of its group, in the business time zone. */
    public String bucketSql(String column) {
        return "date_trunc('" + granularity.sqlUnit() + "', " + column + " at time zone '" + ZONE.getId() + "')::date";
    }
}
