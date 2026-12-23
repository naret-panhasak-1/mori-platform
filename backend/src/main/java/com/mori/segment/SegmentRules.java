package com.mori.segment;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * The conditions of a customer segment. Every condition that is set must hold (they are combined with AND);
 * a null condition is ignored. "Orders" and "spend" count a customer's paid orders that were not cancelled or
 * refunded.
 *
 * @param minOrders          at least this many orders
 * @param maxOrders          at most this many orders (0 = customers who never ordered)
 * @param minSpend           spent at least this much in total
 * @param maxSpend           spent at most this much in total
 * @param orderedWithinDays  placed an order in the last N days
 * @param inactiveDays       no order in the last N days (and registered more than N days ago)
 * @param joinedWithinDays   registered in the last N days
 * @param hasMembershipCard  true = has an active linked card, false = has none
 * @param tierIds            currently in one of these membership tiers
 * @param orderedAtOutletId  has ordered at this outlet
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SegmentRules(Integer minOrders, Integer maxOrders, BigDecimal minSpend, BigDecimal maxSpend,
                           Integer orderedWithinDays, Integer inactiveDays, Integer joinedWithinDays,
                           Boolean hasMembershipCard, List<UUID> tierIds, UUID orderedAtOutletId) {

    private static final int MAX_DAYS = 3650;

    /** True when no condition is set at all. */
    @JsonIgnore
    public boolean isEmpty() {
        return minOrders == null && maxOrders == null && minSpend == null && maxSpend == null
                && orderedWithinDays == null && inactiveDays == null && joinedWithinDays == null
                && hasMembershipCard == null && (tierIds == null || tierIds.isEmpty()) && orderedAtOutletId == null;
    }

    /** @return null when the rules are usable, otherwise a reason an admin can act on */
    public String problem() {
        if (isEmpty()) {
            return "Add at least one condition";
        }
        if (minOrders != null && minOrders < 0 || maxOrders != null && maxOrders < 0) {
            return "Order counts cannot be negative";
        }
        if (minOrders != null && maxOrders != null && minOrders > maxOrders) {
            return "The minimum number of orders is above the maximum";
        }
        if (minSpend != null && minSpend.signum() < 0 || maxSpend != null && maxSpend.signum() < 0) {
            return "Spend cannot be negative";
        }
        if (minSpend != null && maxSpend != null && minSpend.compareTo(maxSpend) > 0) {
            return "The minimum spend is above the maximum";
        }
        for (Integer days : new Integer[] {orderedWithinDays, inactiveDays, joinedWithinDays}) {
            if (days != null && (days < 1 || days > MAX_DAYS)) {
                return "Day counts must be between 1 and " + MAX_DAYS;
            }
        }
        return null;
    }
}
