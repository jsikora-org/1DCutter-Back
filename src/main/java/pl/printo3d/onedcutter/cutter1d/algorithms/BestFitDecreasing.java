package pl.printo3d.onedcutter.cutter1d.algorithms;

import java.util.ArrayList;
import java.util.List;

/**
 * Best Fit Decreasing: odcinki od najdłuższego; każdy trafia na otwarty pręt, na którym zostanie najmniej
 * wolnego miejsca. Nowy pręt bierzemy z najdłuższego dostępnego surowca (więcej się zmieści), a na koniec
 * każdy pręt przenosimy na najkrótszy dostępny surowiec, który nadal mieści jego zawartość.
 */
public final class BestFitDecreasing {

    private BestFitDecreasing() {
    }

    private static final class Bar {
        int stock;
        final int[] counts;
        long used;

        Bar(int stock, int items) {
            this.stock = stock;
            this.counts = new int[items];
        }
    }

    public static Solution solve(CuttingProblem p) {
        int n = p.items();
        int[] avail = p.stockAvailable.clone();
        List<Bar> bars = new ArrayList<>();
        Solution sol = new Solution(n);

        for (int i = 0; i < n; i++) { // items już malejąco
            for (int k = 0; k < p.demand[i]; k++) {
                Bar best = null;
                long bestLeft = Long.MAX_VALUE;
                for (Bar b : bars) {
                    long left = p.stockCapacity[b.stock] - b.used - p.itemWeight[i];
                    if (left >= 0 && left < bestLeft) {
                        bestLeft = left;
                        best = b;
                    }
                }
                if (best == null) {
                    int s = longestAvailable(p, avail, p.itemWeight[i], true);
                    if (s < 0) {
                        s = longestAvailable(p, avail, p.itemWeight[i], false);
                    }
                    if (s < 0) {
                        sol.unfitted[i]++;
                        continue;
                    }
                    avail[s]--;
                    best = new Bar(s, n);
                    bars.add(best);
                }
                best.counts[i]++;
                best.used += p.itemWeight[i];
            }
        }

        // dopasowanie surowca: najpełniejsze pręty pierwsze dostają krótsze kawałki surowca
        bars.sort((a, b) -> Long.compare(b.used, a.used));
        for (Bar b : bars) {
            // najpierw na resztkę z magazynu (też dłuższą — jest "darmowa"), potem na krótszy nowy surowiec;
            // z resztki przenosimy tylko na krótszą resztkę
            int target = shortestAvailable(p, avail, b.used, true);
            boolean move = target >= 0 && (!p.stockOffcut[b.stock] || p.stockCapacity[target] < p.stockCapacity[b.stock]);
            if (!move && !p.stockOffcut[b.stock]) {
                target = shortestAvailable(p, avail, b.used, false);
                move = target >= 0 && p.stockCapacity[target] < p.stockCapacity[b.stock];
            }
            if (move) {
                avail[target]--;
                avail[b.stock]++;
                b.stock = target;
            }
        }

        for (Bar b : bars) {
            sol.add(b.stock, b.counts, 1);
        }
        for (int i = 0; i < n; i++) {
            sol.unfitted[i] += p.unfittable[i];
        }
        return sol.merged();
    }

    static int longestAvailable(CuttingProblem p, int[] avail, long need, boolean offcut) {
        int best = -1;
        for (int s = 0; s < p.stocks(); s++) {
            if (avail[s] > 0 && p.stockOffcut[s] == offcut && p.stockCapacity[s] >= need && (best < 0 || p.stockCapacity[s] > p.stockCapacity[best])) {
                best = s;
            }
        }
        return best;
    }

    static int shortestAvailable(CuttingProblem p, int[] avail, long need, boolean offcut) {
        int best = -1;
        for (int s = 0; s < p.stocks(); s++) {
            if (avail[s] > 0 && p.stockOffcut[s] == offcut && p.stockCapacity[s] >= need && (best < 0 || p.stockCapacity[s] < p.stockCapacity[best])) {
                best = s;
            }
        }
        return best;
    }
}
