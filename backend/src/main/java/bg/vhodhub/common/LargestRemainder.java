package bg.vhodhub.common;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

/** Splits an integer amount proportionally to weights so that the parts sum EXACTLY to the total. Deterministic. */
public final class LargestRemainder {
    private LargestRemainder() {}

    public static long[] allocate(long total, List<BigDecimal> weights) {
        BigDecimal sum = weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.signum() <= 0) throw BusinessException.unprocessable("NO_SPLIT_BASIS", "Split basis sums to zero");

        int n = weights.size();
        long[] out = new long[n];
        BigDecimal[] rem = new BigDecimal[n];
        BigDecimal t = BigDecimal.valueOf(total);
        long assigned = 0;

        for (int i = 0; i < n; i++) {
            BigDecimal num = t.multiply(weights.get(i));
            BigDecimal q = num.divideToIntegralValue(sum);
            out[i] = q.longValueExact();
            rem[i] = num.subtract(q.multiply(sum));        // exact remainder numerator (common denominator = sum)
            assigned += out[i];
        }

        long left = total - assigned;
        Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        Arrays.sort(idx, (a, b) -> {
            int c = rem[b].compareTo(rem[a]);               // largest remainder first
            return c != 0 ? c : Integer.compare(a, b);      // ties: stable by position
        });
        for (int k = 0; k < left; k++) out[idx[k]]++;
        return out;
    }
}
