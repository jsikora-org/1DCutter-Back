package pl.printo3d.onedcutter.cutter1d.algorithms;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Relaksacja LP problemu rozkroju (Gilmore–Gomory) rozwiązywana generowaniem kolumn.
 *
 * Master:  min Σ c_s·x_p + Σ M·u_i
 *          Σ_p a_ip·x_p + u_i − e_i = d_i     (popyt; u_i = "nie da się wyprodukować", kara M)
 *          Σ_{p na surowcu s} x_p + t_s = A_s (dostępność surowca)
 * Pricing: dla każdego surowca s plecak max Σ y_i·a_i przy Σ a_i·(len_i+rzaz) ≤ L_s+rzaz;
 *          wzór wchodzi, gdy c_s − Σ y_i·a_i − y_s < 0.
 */
final class ColumnGeneration {

    record Column(Solution.Pattern pattern, double value) {
    }

    record Result(List<Column> columns, double objective, double unmet) {
    }

    private static final long KNAPSACK_NODES = 200_000;

    private ColumnGeneration() {
    }

    static Result run(CuttingProblem p, long deadlineNanos) {
        int n = p.items();
        int s = p.stocks();
        int m = n + s;
        double[] b = new double[m];
        for (int i = 0; i < n; i++) {
            b[i] = p.demand[i];
        }
        for (int j = 0; j < s; j++) {
            b[n + j] = p.stockAvailable[j];
        }
        RevisedSimplex lp = new RevisedSimplex(b);

        double maxCost = 1;
        for (int j = 0; j < s; j++) {
            maxCost = Math.max(maxCost, p.cost(j));
        }
        double penalty = 10 * maxCost + 1;

        int[] basis = new int[m];
        for (int i = 0; i < n; i++) {
            basis[i] = lp.addColumn(unit(m, i, 1), penalty); // u_i
        }
        for (int j = 0; j < s; j++) {
            basis[n + j] = lp.addColumn(unit(m, n + j, 1), 0); // t_s
        }
        int unmetEnd = n;
        for (int i = 0; i < n; i++) {
            lp.addColumn(unit(m, i, -1), 0); // nadwyżka e_i
        }
        lp.setIdentityBasis(basis);

        List<Solution.Pattern> patterns = new ArrayList<>();
        List<Integer> patternCol = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        // kolumny startowe: wzory jednorodne + wzory z BFD
        for (int j = 0; j < s; j++) {
            if (p.stockAvailable[j] == 0) {
                continue;
            }
            for (int i = 0; i < n; i++) {
                int k = (int) Math.min(p.demand[i], p.stockCapacity[j] / p.itemWeight[i]);
                if (k > 0) {
                    int[] counts = new int[n];
                    counts[i] = k;
                    addPattern(p, lp, new Solution.Pattern(j, counts), patterns, patternCol, seen);
                }
            }
        }
        for (Solution.Placed pl : BestFitDecreasing.solve(p).placed) {
            addPattern(p, lp, pl.pattern(), patterns, patternCol, seen);
        }

        for (int round = 0; round < 500 && System.nanoTime() < deadlineNanos; round++) {
            lp.solve(10_000);
            double[] y = lp.duals();
            boolean added = false;
            for (int j = 0; j < s; j++) {
                if (p.stockAvailable[j] == 0) {
                    continue;
                }
                double[] v = new double[n];
                int[] ub = new int[n];
                for (int i = 0; i < n; i++) {
                    v[i] = y[i];
                    ub[i] = (int) Math.min(p.demand[i], p.stockCapacity[j] / p.itemWeight[i]);
                }
                BoundedKnapsack.Result best = BoundedKnapsack.solve(v, p.itemWeight, ub, p.stockCapacity[j], KNAPSACK_NODES);
                double reduced = p.cost(j) - best.value() - y[n + j];
                if (reduced < -1e-7) {
                    added |= addPattern(p, lp, new Solution.Pattern(j, best.x()), patterns, patternCol, seen);
                }
            }
            if (!added) {
                break;
            }
        }
        lp.solve(10_000);

        List<Column> result = new ArrayList<>();
        for (int k = 0; k < patterns.size(); k++) {
            result.add(new Column(patterns.get(k), lp.value(patternCol.get(k))));
        }
        double unmet = 0;
        for (int i = 0; i < unmetEnd; i++) {
            unmet += lp.value(i);
        }
        return new Result(result, lp.objective(), unmet);
    }

    private static boolean addPattern(CuttingProblem p, RevisedSimplex lp, Solution.Pattern pattern,
            List<Solution.Pattern> patterns, List<Integer> patternCol, Set<String> seen) {
        boolean empty = true;
        for (int c : pattern.counts()) {
            empty &= c == 0;
        }
        if (empty || !p.fits(pattern.stock(), pattern.counts()) || !seen.add(pattern.key())) {
            return false;
        }
        int n = p.items();
        double[] a = new double[n + p.stocks()];
        for (int i = 0; i < n; i++) {
            a[i] = pattern.counts()[i];
        }
        a[n + pattern.stock()] = 1;
        patterns.add(pattern);
        patternCol.add(lp.addColumn(a, p.cost(pattern.stock())));
        return true;
    }

    private static double[] unit(int m, int i, double v) {
        double[] a = new double[m];
        a[i] = v;
        return a;
    }
}
