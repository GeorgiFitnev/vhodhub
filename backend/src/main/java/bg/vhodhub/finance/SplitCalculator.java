package bg.vhodhub.finance;

import bg.vhodhub.common.LargestRemainder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Pure function: no I/O, trivially unit-testable. Parts always sum exactly to the total. Zero-weight units get no row. */
public final class SplitCalculator {
    private SplitCalculator() {}

    public record Unit(UUID apartmentId, int residents, BigDecimal share) {}
    public record Share(UUID apartmentId, long amountMinor, BigDecimal basis) {}

    public static List<Share> split(long totalMinor, SplitRule rule, List<Unit> units) {
        List<BigDecimal> weights = units.stream().map(u -> weight(rule, u)).toList();
        long[] parts = LargestRemainder.allocate(totalMinor, weights);
        List<Share> out = new ArrayList<>(units.size());
        for (int i = 0; i < units.size(); i++)
            if (parts[i] > 0) out.add(new Share(units.get(i).apartmentId(), parts[i], weights.get(i)));
        return out;
    }

    static BigDecimal weight(SplitRule rule, Unit u) {
        return switch (rule) {
            case EQUAL_PER_UNIT      -> BigDecimal.ONE;
            case PER_RESIDENT        -> BigDecimal.valueOf(u.residents());
            case BY_OWNERSHIP_SHARE  -> u.share();
        };
    }
}
