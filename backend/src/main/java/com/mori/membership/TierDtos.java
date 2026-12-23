package com.mori.membership;

import com.mori.membership.TierResolver.Standing;
import com.mori.membership.TierResolver.Tier;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class TierDtos {

    private TierDtos() {
    }

    public record TierDto(UUID id, String name, BigDecimal minSpend, int bonusPointsPercent, String benefits) {

        public static TierDto from(Tier t) {
            return t == null ? null
                    : new TierDto(t.id(), t.name(), t.minSpend(), t.bonusPointsPercent(), t.benefits());
        }
    }

    /** What the customer sees: their tier, the next one, how much more to spend, and the full ladder. */
    public record TierStandingDto(TierDto current, TierDto next, BigDecimal spend, BigDecimal remainingToNext,
                                  List<TierDto> tiers) {

        public static TierStandingDto from(Standing s, List<Tier> ladder) {
            return new TierStandingDto(TierDto.from(s.current()), TierDto.from(s.next()), s.spend(),
                    s.remainingToNext(), ladder.stream().map(TierDto::from).toList());
        }
    }
}
