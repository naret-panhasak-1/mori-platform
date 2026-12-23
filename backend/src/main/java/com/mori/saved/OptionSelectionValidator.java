package com.mori.saved;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Checks that a set of chosen options is a valid customisation of a drink: every option exists, is active and
 * belongs to the drink, none is chosen twice, and every option group gets between its minimum and maximum.
 * The same rules the pricing service applies at checkout.
 */
public final class OptionSelectionValidator {

    private OptionSelectionValidator() {
    }

    /** An option group attached to the drink. */
    public record GroupRule(UUID id, String name, int minSelect, int maxSelect) {
    }

    /** A chosen option as found in the catalog (null when the id does not exist). */
    public record OptionRef(UUID id, UUID groupId, String name, boolean active) {
    }

    /** @return null when the selection is valid, otherwise a customer-readable reason */
    public static String problem(List<GroupRule> groups, List<UUID> chosenIds, Map<UUID, OptionRef> catalog) {
        Set<UUID> unique = new HashSet<>(chosenIds);
        if (unique.size() != chosenIds.size()) {
            return "An option was selected more than once";
        }
        Map<UUID, GroupRule> byId = new HashMap<>();
        groups.forEach(g -> byId.put(g.id(), g));
        Map<UUID, Integer> perGroup = new HashMap<>();
        for (UUID optionId : chosenIds) {
            OptionRef option = catalog.get(optionId);
            if (option == null || !option.active()) {
                return "A selected option is no longer available";
            }
            if (!byId.containsKey(option.groupId())) {
                return "Option '" + option.name() + "' cannot be used with this drink";
            }
            perGroup.merge(option.groupId(), 1, Integer::sum);
        }
        for (GroupRule group : groups) {
            int count = perGroup.getOrDefault(group.id(), 0);
            if (count < group.minSelect() || count > group.maxSelect()) {
                return "Choose between " + group.minSelect() + " and " + group.maxSelect() + " option(s) for "
                        + group.name();
            }
        }
        return null;
    }
}
