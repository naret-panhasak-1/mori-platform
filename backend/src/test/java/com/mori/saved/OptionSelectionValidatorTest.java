package com.mori.saved;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.mori.saved.OptionSelectionValidator.GroupRule;
import com.mori.saved.OptionSelectionValidator.OptionRef;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OptionSelectionValidatorTest {

    private final GroupRule size = new GroupRule(UUID.randomUUID(), "Size", 1, 1);
    private final GroupRule toppings = new GroupRule(UUID.randomUUID(), "Toppings", 0, 2);
    private final List<GroupRule> groups = List.of(size, toppings);
    private final Map<UUID, OptionRef> catalog = new HashMap<>();

    private OptionRef option(GroupRule group, String name, boolean active) {
        OptionRef ref = new OptionRef(UUID.randomUUID(), group.id(), name, active);
        catalog.put(ref.id(), ref);
        return ref;
    }

    @Test
    void acceptsAValidSelection() {
        OptionRef large = option(size, "Large", true);
        OptionRef pearl = option(toppings, "Pearl", true);
        assertNull(OptionSelectionValidator.problem(groups, List.of(large.id(), pearl.id()), catalog));
    }

    @Test
    void aRequiredGroupMustBeChosen() {
        OptionRef pearl = option(toppings, "Pearl", true);
        assertEquals("Choose between 1 and 1 option(s) for Size",
                OptionSelectionValidator.problem(groups, List.of(pearl.id()), catalog));
    }

    @Test
    void cannotExceedTheGroupMaximum() {
        OptionRef large = option(size, "Large", true);
        OptionRef a = option(toppings, "Pearl", true);
        OptionRef b = option(toppings, "Jelly", true);
        OptionRef c = option(toppings, "Pudding", true);
        assertEquals("Choose between 0 and 2 option(s) for Toppings",
                OptionSelectionValidator.problem(groups, List.of(large.id(), a.id(), b.id(), c.id()), catalog));
    }

    @Test
    void rejectsUnknownInactiveAndForeignOptions() {
        OptionRef large = option(size, "Large", true);
        OptionRef gone = option(toppings, "Old topping", false);
        GroupRule other = new GroupRule(UUID.randomUUID(), "Sugar", 0, 1);
        OptionRef foreign = option(other, "50%", true);
        assertEquals("A selected option is no longer available",
                OptionSelectionValidator.problem(groups, List.of(large.id(), gone.id()), catalog));
        assertEquals("A selected option is no longer available",
                OptionSelectionValidator.problem(groups, List.of(large.id(), UUID.randomUUID()), catalog));
        assertEquals("Option '50%' cannot be used with this drink",
                OptionSelectionValidator.problem(groups, List.of(large.id(), foreign.id()), catalog));
    }

    @Test
    void rejectsDuplicates() {
        OptionRef large = option(size, "Large", true);
        assertEquals("An option was selected more than once",
                OptionSelectionValidator.problem(groups, List.of(large.id(), large.id()), catalog));
    }
}
