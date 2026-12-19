package pl.printo3d.onedcutter.cutter1d.algorithms;

import java.util.Comparator;
import java.util.List;

/**
 * Minimalny odpad (albo koszt, gdy liczone są ceny): relaksacja LP przez generowanie kolumn, potem
 * zaokrąglanie sekwencyjne — bierzemy całkowite części x_p, na reszcie popytu znowu LP, aż zostanie
 * niewiele; ostatek dokłada Best Fit Decreasing. LP z pierwszej rundy to dolna granica: jeśli wynik ją
 * osiąga, rozwiązanie jest optymalne (provenOptimal).
 */
public final class MinWasteSolver {

    private MinWasteSolver() {
    }

    public static Solution solve(CuttingProblem p, long deadlineNanos) {
        int n = p.items();
        int[] demand = p.demand.clone();
        int[] avail = p.stockAvailable.clone();
        Solution sol = new Solution(n);
        Double lowerBound = null;

        for (int round = 0; round < 30 && sum(demand) > 0 && System.nanoTime() < deadlineNanos; round++) {
            ColumnGeneration.Result lp = ColumnGeneration.run(p.residual(demand, avail), deadlineNanos);
            if (round == 0 && lp.unmet() < 1e-6 && !p.hasOffcuts()) {
                lowerBound = lp.objective();
            }
            boolean progress = false;
            List<ColumnGeneration.Column> cols = lp.columns().stream()
                    .filter(c -> c.value() >= 1 - 1e-9)
                    .sorted(Comparator.comparingDouble(ColumnGeneration.Column::value).reversed())
                    .toList();
            for (ColumnGeneration.Column c : cols) {
                int[] a = c.pattern().counts();
                int times = Math.min((int) Math.floor(c.value() + 1e-9), avail[c.pattern().stock()]);
                for (int i = 0; i < n; i++) {
                    if (a[i] > 0) {
                        times = Math.min(times, demand[i] / a[i]);
                    }
                }
                if (times > 0) {
                    sol.add(c.pattern().stock(), a, times);
                    avail[c.pattern().stock()] -= times;
                    for (int i = 0; i < n; i++) {
                        demand[i] -= a[i] * times;
                    }
                    progress = true;
                }
            }
            if (!progress) {
                break;
            }
        }

        // ostatek: BFD na resztkowym popycie i surowcu
        Solution rest = BestFitDecreasing.solve(p.residual(demand, avail));
        sol.placed.addAll(rest.placed);
        for (int i = 0; i < n; i++) {
            sol.unfitted[i] = rest.unfitted[i] + p.unfittable[i];
        }
        Solution result = sol.merged();

        // siatka bezpieczeństwa: nigdy gorzej niż samo BFD
        Solution bfd = BestFitDecreasing.solve(p);
        if (bfd.betterThan(result, p)) {
            result = bfd;
        }

        result.lowerBound = lowerBound;
        result.provenOptimal = lowerBound != null && result.unfittedCount() == sumUnfittable(p)
                && isOptimal(p, result, lowerBound);
        return result;
    }

    private static boolean isOptimal(CuttingProblem p, Solution s, double lb) {
        double obj = s.objective(p);
        if (obj <= lb + 1e-6) {
            return true;
        }
        // jeden typ surowca i cel = długość: liczba prętów ≥ ⌈LP/L⌉
        long usedTypes = s.placed.stream().map(x -> x.pattern().stock()).distinct().count();
        if (!p.byPrice && p.stocks() == 1 && usedTypes <= 1) {
            double l = p.stockLength[0];
            return s.bars() <= Math.ceil(lb / l - 1e-6);
        }
        return false;
    }

    private static int sumUnfittable(CuttingProblem p) {
        return sum(p.unfittable);
    }

    static int sum(int[] a) {
        int s = 0;
        for (int v : a) {
            s += v;
        }
        return s;
    }
}
