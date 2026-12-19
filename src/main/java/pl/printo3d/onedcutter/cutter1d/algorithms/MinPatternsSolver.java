package pl.printo3d.onedcutter.cutter1d.algorithms;

/**
 * Najmniej różnych rozkrojów (wzorów) — Sequential Heuristic Procedure (Haessler): szukamy wzoru, który
 * da się powtórzyć wiele razy (wysoka "częstość") przy małym odpadzie, używamy go tyle razy, ile pozwala
 * popyt, i powtarzamy na reszcie. Gdy takiego wzoru brak, luzujemy wymagania (najpierw częstość, potem
 * tolerancję odpadu). Wynik: mało wzorów o dużej krotności.
 *
 * Kilka przebiegów z różną startową tolerancją odpadu; wybieramy ten z najmniejszą liczbą wzorów spośród
 * tych, które zużywają najwyżej (1 + maxExtra) × materiał rozwiązania minimalnego odpadu.
 */
public final class MinPatternsSolver {

    private static final double[] START_TOLERANCES = { 0.002, 0.005, 0.01, 0.02, 0.03, 0.05, 0.08, 0.12, 0.2 };
    private static final long KNAPSACK_NODES = 100_000;

    private MinPatternsSolver() {
    }

    /** @param maxExtra dopuszczalny dodatkowy materiał względem minimum, np. 0.05 = 5% */
    public static Solution solve(CuttingProblem p, double maxExtra, long deadlineNanos) {
        Solution minWaste = MinWasteSolver.solve(p, deadlineNanos);
        double limit = minWaste.objective(p) * (1 + Math.max(0, maxExtra)) + 1e-6;

        Solution best = minWaste;
        for (double tol : START_TOLERANCES) {
            if (System.nanoTime() > deadlineNanos) {
                break;
            }
            Solution s = shp(p, tol);
            boolean allowed = s.unfittedCount() <= minWaste.unfittedCount() && s.objective(p) <= limit;
            if (allowed && (s.patternCount() < best.patternCount()
                    || (s.patternCount() == best.patternCount() && s.objective(p) < best.objective(p)))) {
                best = s;
            }
        }
        best.lowerBound = minWaste.lowerBound;
        best.provenOptimal = false;
        return best;
    }

    static Solution shp(CuttingProblem p, double startTolerance) {
        int n = p.items();
        int[] demand = p.demand.clone();
        int[] avail = p.stockAvailable.clone();
        Solution sol = new Solution(n);

        while (MinWasteSolver.sum(demand) > 0) {
            Choice choice = null;
            search:
            for (double tol = startTolerance; ; tol = Math.min(1, tol * 2)) {
                int maxD = 0;
                for (int d : demand) {
                    maxD = Math.max(maxD, d);
                }
                for (int f = maxD; f >= 1; f -= Math.max(1, f / 8)) {
                    choice = bestPattern(p, demand, avail, f, tol);
                    if (choice != null) {
                        break search;
                    }
                }
                if (tol >= 1) {
                    break;
                }
            }
            if (choice == null) {
                break; // brak surowca na resztę
            }
            int times = avail[choice.stock];
            for (int i = 0; i < n; i++) {
                if (choice.counts[i] > 0) {
                    times = Math.min(times, demand[i] / choice.counts[i]);
                }
            }
            sol.add(choice.stock, choice.counts, times);
            avail[choice.stock] -= times;
            for (int i = 0; i < n; i++) {
                demand[i] -= choice.counts[i] * times;
            }
        }
        for (int i = 0; i < n; i++) {
            sol.unfitted[i] = demand[i] + p.unfittable[i];
        }
        return sol.merged();
    }

    private record Choice(int stock, int[] counts, double wasteFraction) {
    }

    /** Najlepiej wypełniony wzór, którego da się użyć co najmniej f razy, z odpadem ≤ tol·L. */
    private static Choice bestPattern(CuttingProblem p, int[] demand, int[] avail, int f, double tol) {
        int n = p.items();
        Choice best = null;
        for (int s = 0; s < p.stocks(); s++) {
            if (avail[s] < f) {
                continue;
            }
            double[] v = new double[n];
            int[] ub = new int[n];
            boolean any = false;
            for (int i = 0; i < n; i++) {
                v[i] = p.itemLength[i];
                ub[i] = (int) Math.min(demand[i] / f, p.stockCapacity[s] / p.itemWeight[i]);
                any |= ub[i] > 0;
            }
            if (!any) {
                continue;
            }
            BoundedKnapsack.Result r = BoundedKnapsack.solve(v, p.itemWeight, ub, p.stockCapacity[s], KNAPSACK_NODES);
            if (r.value() <= 0) {
                continue;
            }
            double waste = p.waste(s, r.x()) / p.stockLength[s];
            // resztka z magazynu wygrywa z nowym surowcem, potem mniejszy odpad
            boolean better = best == null || (p.stockOffcut[s] && !p.stockOffcut[best.stock])
                    || (p.stockOffcut[s] == p.stockOffcut[best.stock] && waste < best.wasteFraction);
            if (waste <= tol + 1e-12 && better) {
                best = new Choice(s, r.x(), waste);
            }
        }
        return best;
    }
}
