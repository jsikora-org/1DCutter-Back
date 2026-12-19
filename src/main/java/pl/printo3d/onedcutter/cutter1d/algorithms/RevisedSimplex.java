package pl.printo3d.onedcutter.cutter1d.algorithms;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimalny simplex zrewidowany: min cᵀx, Ax = b, x ≥ 0, z jawną odwrotnością bazy (m jest tu małe:
 * typy odcinków + typy surowca). Bazę startową podaje wywołujący — musi to być macierz jednostkowa
 * z dopuszczalnym rozwiązaniem (w CG: zmienne "niewyprodukowane" i luzy surowca), więc bez fazy I.
 * Kolumny można dokładać między kolejnymi solve() (generowanie kolumn).
 */
final class RevisedSimplex {

    private static final double EPS = 1e-9;

    private final int m;
    private final double[] b;
    private final List<double[]> cols = new ArrayList<>();
    private final List<Double> costs = new ArrayList<>();
    private int[] basis;
    private double[][] binv;
    private double[] xB;

    RevisedSimplex(double[] b) {
        this.m = b.length;
        this.b = b.clone();
    }

    int addColumn(double[] a, double cost) {
        cols.add(a);
        costs.add(cost);
        return cols.size() - 1;
    }

    /** Kolumny bazowe muszą tworzyć macierz jednostkową (w kolejności wierszy). */
    void setIdentityBasis(int[] basisCols) {
        basis = basisCols.clone();
        binv = new double[m][m];
        for (int i = 0; i < m; i++) {
            binv[i][i] = 1;
        }
        xB = b.clone();
    }

    /** Optymalizuje na bieżącym zbiorze kolumn. */
    void solve(int maxIterations) {
        int degenerate = 0;
        for (int it = 0; it < maxIterations; it++) {
            double[] y = duals();
            boolean bland = degenerate > 50;
            int enter = -1;
            double bestRc = -EPS;
            for (int j = 0; j < cols.size(); j++) {
                if (isBasic(j)) {
                    continue;
                }
                double rc = costs.get(j) - dot(y, cols.get(j));
                if (rc < bestRc) {
                    bestRc = rc;
                    enter = j;
                    if (bland) {
                        break;
                    }
                }
            }
            if (enter < 0) {
                return; // optimum
            }
            double[] d = times(binv, cols.get(enter));
            int leave = -1;
            double ratio = Double.POSITIVE_INFINITY;
            for (int i = 0; i < m; i++) {
                if (d[i] > EPS) {
                    double r = xB[i] / d[i];
                    if (r < ratio - EPS || (Math.abs(r - ratio) <= EPS && leave >= 0 && basis[i] < basis[leave])) {
                        ratio = r;
                        leave = i;
                    }
                }
            }
            if (leave < 0) {
                return; // nieograniczony — przy naszych danych nie występuje
            }
            degenerate = ratio < EPS ? degenerate + 1 : 0;
            pivot(leave, enter, d);
        }
    }

    double[] duals() {
        double[] y = new double[m];
        for (int k = 0; k < m; k++) {
            double c = costs.get(basis[k]);
            if (c != 0) {
                for (int i = 0; i < m; i++) {
                    y[i] += c * binv[k][i];
                }
            }
        }
        return y;
    }

    /** Wartość zmiennej (0 dla niebazowych). */
    double value(int col) {
        for (int i = 0; i < m; i++) {
            if (basis[i] == col) {
                return Math.max(0, xB[i]);
            }
        }
        return 0;
    }

    double objective() {
        double z = 0;
        for (int i = 0; i < m; i++) {
            z += costs.get(basis[i]) * xB[i];
        }
        return z;
    }

    int columns() {
        return cols.size();
    }

    private boolean isBasic(int j) {
        for (int k : basis) {
            if (k == j) {
                return true;
            }
        }
        return false;
    }

    private void pivot(int r, int enter, double[] d) {
        double piv = d[r];
        for (int c = 0; c < m; c++) {
            binv[r][c] /= piv;
        }
        xB[r] /= piv;
        for (int i = 0; i < m; i++) {
            if (i != r && Math.abs(d[i]) > 0) {
                double f = d[i];
                for (int c = 0; c < m; c++) {
                    binv[i][c] -= f * binv[r][c];
                }
                xB[i] -= f * xB[r];
            }
        }
        basis[r] = enter;
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) {
            s += a[i] * b[i];
        }
        return s;
    }

    private static double[] times(double[][] mtx, double[] v) {
        double[] r = new double[mtx.length];
        for (int i = 0; i < mtx.length; i++) {
            r[i] = dot(mtx[i], v);
        }
        return r;
    }
}
