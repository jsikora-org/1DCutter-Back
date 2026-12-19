package pl.printo3d.onedcutter.cutter1d.algorithms;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Wynik: lista wzorów (typ surowca + ile sztuk każdego odcinka) z krotnością oraz niezmieszczone odcinki. */
public final class Solution {

    public record Pattern(int stock, int[] counts) {
        String key() {
            return stock + ":" + Arrays.toString(counts);
        }
    }

    public record Placed(Pattern pattern, int times) {
    }

    public final List<Placed> placed = new ArrayList<>();
    public final int[] unfitted;
    /** Dolna granica celu (z relaksacji LP) — tylko MIN_WASTE. */
    public Double lowerBound;
    public boolean provenOptimal;

    public Solution(int items) {
        this.unfitted = new int[items];
    }

    public void add(int stock, int[] counts, int times) {
        if (times > 0) {
            placed.add(new Placed(new Pattern(stock, counts.clone()), times));
        }
    }

    /** Scala identyczne wzory. */
    public Solution merged() {
        Map<String, Placed> map = new LinkedHashMap<>();
        for (Placed p : placed) {
            map.merge(p.pattern().key(), p, (a, b) -> new Placed(a.pattern(), a.times() + b.times()));
        }
        Solution s = new Solution(unfitted.length);
        s.placed.addAll(map.values());
        System.arraycopy(unfitted, 0, s.unfitted, 0, unfitted.length);
        s.lowerBound = lowerBound;
        s.provenOptimal = provenOptimal;
        return s;
    }

    public int unfittedCount() {
        return Arrays.stream(unfitted).sum();
    }

    public int patternCount() {
        return (int) placed.stream().map(p -> p.pattern().key()).distinct().count();
    }

    public int bars() {
        return placed.stream().mapToInt(Placed::times).sum();
    }

    /** Wartość celu: koszt albo długość zużytego surowca. */
    public double objective(CuttingProblem p) {
        return placed.stream().mapToDouble(x -> p.cost(x.pattern().stock()) * x.times()).sum();
    }

    public double material(CuttingProblem p) {
        return placed.stream().mapToDouble(x -> p.stockLength[x.pattern().stock()] * x.times()).sum();
    }

    /** Porównanie: mniej niezmieszczonych > niższy cel. */
    public boolean betterThan(Solution other, CuttingProblem p) {
        if (other == null) {
            return true;
        }
        if (unfittedCount() != other.unfittedCount()) {
            return unfittedCount() < other.unfittedCount();
        }
        return objective(p) < other.objective(p) - 1e-9;
    }
}
