package com.mori.segment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mori.segment.SegmentQueryBuilder.Query;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SegmentQueryBuilderTest {

    private static SegmentRules rules(Integer minOrders, Integer maxOrders, BigDecimal minSpend, BigDecimal maxSpend,
                                      Integer orderedWithin, Integer inactive, Integer joined, Boolean card,
                                      List<UUID> tiers, UUID outlet) {
        return new SegmentRules(minOrders, maxOrders, minSpend, maxSpend, orderedWithin, inactive, joined, card,
                tiers, outlet);
    }

    private static SegmentRules only() {
        return rules(null, null, null, null, null, null, null, null, null, null);
    }

    @Test
    void emptyRulesAreRejected() {
        assertTrue(only().isEmpty());
        assertEquals("Add at least one condition", only().problem());
        assertTrue(rules(null, null, null, null, null, null, null, null, List.of(), null).isEmpty());
    }

    @Test
    void validatesRanges() {
        assertNull(rules(1, 5, null, null, null, null, null, null, null, null).problem());
        assertNotNull(rules(5, 1, null, null, null, null, null, null, null, null).problem());
        assertNotNull(rules(-1, null, null, null, null, null, null, null, null, null).problem());
        assertNotNull(rules(null, null, new BigDecimal("10"), new BigDecimal("5"), null, null, null, null, null, null)
                .problem());
        assertNotNull(rules(null, null, new BigDecimal("-1"), null, null, null, null, null, null, null).problem());
        assertNotNull(rules(null, null, null, null, 0, null, null, null, null, null).problem());
        assertNotNull(rules(null, null, null, null, null, 4000, null, null, null, null).problem());
        assertNull(rules(null, 0, null, null, null, null, null, null, null, null).problem());
    }

    @Test
    void alwaysRestrictsToActiveCustomersAndBindsEveryValue() {
        Query q = SegmentQueryBuilder.customerIds(rules(2, null, new BigDecimal("50"), null, 14, null, null, null,
                null, null));
        assertTrue(q.sql().startsWith("select c.id from users c "));
        assertTrue(q.sql().contains("c.role = 'CUSTOMER' and c.status = 'ACTIVE'"));
        assertEquals(List.of(2, new BigDecimal("50"), 14), q.args());
        assertEquals(3, q.sql().chars().filter(ch -> ch == '?').count());
    }

    @Test
    void parameterCountAlwaysMatchesPlaceholders() {
        UUID tierA = UUID.randomUUID();
        UUID tierB = UUID.randomUUID();
        UUID outlet = UUID.randomUUID();
        Query q = SegmentQueryBuilder.customerIds(rules(1, 9, new BigDecimal("1"), new BigDecimal("99"), 30, 60, 90,
                true, List.of(tierA, tierB), outlet));
        assertEquals(q.args().size(), q.sql().chars().filter(ch -> ch == '?').count());
        assertEquals(List.of(1, 9, new BigDecimal("1"), new BigDecimal("99"), 30, 60, 60, 90, tierA, tierB, outlet),
                q.args());
    }

    @Test
    void cardConditionUsesExistsOrNotExists() {
        assertTrue(SegmentQueryBuilder.customerIds(rules(null, null, null, null, null, null, null, true, null, null))
                .sql().contains(" and exists (select 1 from membership_cards"));
        String none = SegmentQueryBuilder.customerIds(rules(null, null, null, null, null, null, null, false, null,
                null)).sql();
        assertTrue(none.contains(" and not exists (select 1 from membership_cards"));
        assertFalse(none.contains("?"));
    }

    @Test
    void customerInputNeverReachesTheSqlText() {
        // Every value is a bound parameter, so no user-supplied text can be concatenated into the statement.
        Query q = SegmentQueryBuilder.customerIds(rules(null, null, null, null, null, null, null, null, null,
                UUID.fromString("11111111-1111-1111-1111-111111111111")));
        assertFalse(q.sql().contains("11111111"));
    }
}
