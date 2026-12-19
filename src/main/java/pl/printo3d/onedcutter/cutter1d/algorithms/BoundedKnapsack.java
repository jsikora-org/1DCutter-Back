package pl.printo3d.onedcutter.cutter1d.algorithms;

import java.util.Arrays;
import java.util.Comparator;

/**
 * Plecak ograniczony: max Σ v_i·x_i przy Σ w_i·x_i ≤ C, 0 ≤ x_i ≤ ub_i całkowite.
 * Branch & bound w głąb (kolejność wg v/w malejąco, ograniczenie z relaksacji ułamkowej) z limitem węzłów —
 * po jego przekroczeniu zwraca najlepsze znalezione (wtedy już tylko heurystycznie).
 */
final class BoundedKnapsack {

    record Result(int[] x, double value) {
    }

    private final double[] v;
    private final long[] w;
    private final int[] ub;
    private final Integer[] order;
    private final long nodeLimit;
    private long nodes;
    private double best = -1;
    private int[] bestX;
    private final int[] cur;

    private BoundedKnapsack(double[] v, long[] w, int[] ub, long nodeLimit) {
        this.v = v;
        this.w = w;
        this.ub = ub;
        this.nodeLimit = nodeLimit;
        this.cur = new int[v.length];
        this.order = new Integer[v.length];
        for (int i = 0; i < v.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingDouble((Integer i) -> -v[i] / w[i]));
    }

    static Result solve(double[] values, long[] weights, int[] upper, long capacity, long nodeLimit) {
        BoundedKnapsack k = new BoundedKnapsack(values, weights, upper, nodeLimit);
        k.bestX = new int[values.length];
        k.best = 0;
        k.dfs(0, capacity, 0);
        return new Result(k.bestX, k.best);
    }

    private void dfs(int depth, long cap, double value) {
        if (value > best + 1e-12) {
            best = value;
            bestX = cur.clone();
        }
        if (depth == order.length || ++nodes > nodeLimit) {
            return;
        }
        if (value + bound(depth, cap) <= best + 1e-12) {
            return;
        }
        int i = order[depth];
        if (v[i] <= 0) {
            return; // dalsze mają jeszcze gorszy stosunek v/w
        }
        int max = (int) Math.min(ub[i], cap / w[i]);
        for (int x = max; x >= 0; x--) {
            cur[i] = x;
            dfs(depth + 1, cap - x * w[i], value + x * v[i]);
            if (nodes > nodeLimit) {
                break;
            }
        }
        cur[i] = 0;
    }

    /** Relaksacja ułamkowa od pozycji depth. */
    private double bound(int depth, long cap) {
        double b = 0;
        for (int k = depth; k < order.length && cap > 0; k++) {
            int i = order[k];
            if (v[i] <= 0) {
                break;
            }
            long take = Math.min(ub[i], cap / w[i]);
            b += take * v[i];
            cap -= take * w[i];
            if (take < ub[i] && cap > 0) {
                b += v[i] * cap / (double) w[i];
                break;
            }
        }
        return b;
    }
}
