package bg.vhodhub.finance;

import bg.vhodhub.common.BusinessException;
import bg.vhodhub.finance.SplitCalculator.*;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.assertj.core.api.Assertions.*;

class SplitCalculatorTest {

    private static Unit u(int residents, String share) { return new Unit(UUID.randomUUID(), residents, new BigDecimal(share)); }
    private static long sum(List<Share> s) { return s.stream().mapToLong(Share::amountMinor).sum(); }

    @Test void equalSplit_distributesRemainderDeterministically() {
        var units = List.of(u(1, "0"), u(1, "0"), u(1, "0"));
        var parts = SplitCalculator.split(10_000, SplitRule.EQUAL_PER_UNIT, units);
        assertThat(parts).extracting(Share::amountMinor).containsExactly(3_334L, 3_333L, 3_333L);
        assertThat(sum(parts)).isEqualTo(10_000);
    }

    @Test void perResident_zeroResidentUnitPaysNothing() {
        var units = List.of(u(2, "0"), u(0, "0"), u(3, "0"));
        var parts = SplitCalculator.split(5_000, SplitRule.PER_RESIDENT, units);
        assertThat(parts).hasSize(2);
        assertThat(parts).extracting(Share::amountMinor).containsExactly(2_000L, 3_000L);
    }

    @Test void byOwnershipShare_proportional() {
        var units = List.of(u(1, "25.5"), u(1, "24.5"), u(1, "50"));
        var parts = SplitCalculator.split(10_000, SplitRule.BY_OWNERSHIP_SHARE, units);
        assertThat(parts).extracting(Share::amountMinor).containsExactly(2_550L, 2_450L, 5_000L);
    }

    @Test void invariant_alwaysSumsToTotal() {
        var rnd = new Random(42);
        for (int run = 0; run < 2_000; run++) {
            int n = 1 + rnd.nextInt(40);
            List<Unit> units = new ArrayList<>();
            for (int i = 0; i < n; i++) units.add(u(rnd.nextInt(6), BigDecimal.valueOf(rnd.nextInt(10_000), 2).toPlainString()));
            long total = 1 + rnd.nextInt(5_000_000);
            for (SplitRule rule : SplitRule.values()) {
                try { assertThat(sum(SplitCalculator.split(total, rule, units))).isEqualTo(total); }
                catch (BusinessException e) { assertThat(e.code()).isEqualTo("NO_SPLIT_BASIS"); }   // all-zero basis is the only legal failure
            }
        }
    }

    @Test void zeroBasis_isRejected() {
        var units = List.of(u(0, "0"), u(0, "0"));
        assertThatThrownBy(() -> SplitCalculator.split(1_000, SplitRule.PER_RESIDENT, units))
                .isInstanceOf(BusinessException.class).hasMessageContaining("zero");
    }
}
