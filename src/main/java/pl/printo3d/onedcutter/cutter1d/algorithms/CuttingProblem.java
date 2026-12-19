package pl.printo3d.onedcutter.cutter1d.algorithms;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import pl.printo3d.onedcutter.cutter1d.models.project.CutUnit;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.project.StockUnit;

/**
 * Znormalizowane dane: typy odcinków (malejąco po długości, z popytem) i typy surowca (długość, dostępność,
 * cena). Długości przeliczone na całkowite jednostki (1/1000), żeby porównania "mieści się" były dokładne.
 *
 * Model rzazu jak w ResolveService.firstFit: n kawałków mieści się na pręcie L, gdy
 * Σ długości + (n-1)·rzaz ≤ L, czyli Σ (długość + rzaz) ≤ L + rzaz — każdy kawałek "waży" długość+rzaz,
 * a pojemność pręta to L+rzaz.
 */
public final class CuttingProblem {

    public static final long SCALE = 1000;

    public final double kerf;
    /** Typy odcinków, malejąco po długości. */
    public final double[] itemLength;
    public final long[] itemWeight;
    public final int[] demand;
    /** Typy surowca w kolejności z formularza. */
    public final double[] stockLength;
    public final long[] stockCapacity;
    public final int[] stockAvailable;
    public final double[] stockPrice;
    public final String[] stockId;
    /** Resztka z magazynu — prawie darmowa w celu optymalizacji, więc zużywana w pierwszej kolejności. */
    public final boolean[] stockOffcut;
    /** Odcinki dłuższe niż jakikolwiek surowiec — od razu "niezmieszczone". */
    public final int[] unfittable;
    /** Optymalizujemy koszt (ceny podane i opcja kosztów włączona) zamiast długości materiału. */
    public final boolean byPrice;

    private CuttingProblem(double kerf, double[] itemLength, int[] demand, double[] stockLength, int[] stockAvailable,
            double[] stockPrice, String[] stockId, boolean[] stockOffcut, int[] unfittable, boolean byPrice) {
        this.stockOffcut = stockOffcut;
        this.kerf = kerf;
        this.itemLength = itemLength;
        this.demand = demand;
        this.stockLength = stockLength;
        this.stockAvailable = stockAvailable;
        this.stockPrice = stockPrice;
        this.stockId = stockId;
        this.unfittable = unfittable;
        this.byPrice = byPrice;
        long kerfUnits = units(kerf);
        this.itemWeight = Arrays.stream(itemLength).mapToLong(l -> units(l) + kerfUnits).toArray();
        this.stockCapacity = Arrays.stream(stockLength).mapToLong(l -> units(l) + kerfUnits).toArray();
    }

    public static CuttingProblem from(ProjectModel project) {
        double kerf = project.getCutOptions() != null && project.getCutOptions().getOptionSzrank() != null
                ? Math.max(0, project.getCutOptions().getOptionSzrank())
                : 0;

        List<StockUnit> stock = project.getStockList();
        int s = stock.size();
        double[] stockLength = new double[s];
        int[] avail = new int[s];
        double[] price = new double[s];
        String[] ids = new String[s];
        boolean[] offcut = new boolean[s];
        for (int j = 0; j < s; j++) {
            StockUnit su = stock.get(j);
            offcut[j] = Boolean.TRUE.equals(su.getFromInventory());
            stockLength[j] = parse(su.getStockLength());
            avail[j] = (int) Math.max(0, Math.round(parse(su.getStockPcs())));
            price[j] = Math.max(0, parse(su.getStockPrice()));
            ids[j] = su.getIdFront() != null ? su.getIdFront() : String.valueOf(j);
        }

        // scalamy powtarzające się długości, malejąco
        Map<Double, Integer> grouped = new TreeMap<>((a, b) -> Double.compare(b, a));
        for (CutUnit c : project.getCutList()) {
            double len = parse(c.getCutLength());
            int pcs = (int) Math.round(parse(c.getCutPcs()));
            if (len > 0 && pcs > 0) {
                grouped.merge(len, pcs, Integer::sum);
            }
        }
        double maxStock = Arrays.stream(stockLength).max().orElse(0);
        List<Double> lens = new ArrayList<>(grouped.keySet());
        double[] itemLength = new double[lens.size()];
        int[] demand = new int[lens.size()];
        int[] unfittable = new int[lens.size()];
        for (int i = 0; i < lens.size(); i++) {
            itemLength[i] = lens.get(i);
            int d = grouped.get(lens.get(i));
            if (itemLength[i] > maxStock + 1e-9) {
                unfittable[i] = d;
            } else {
                demand[i] = d;
            }
        }

        boolean priceMode = project.getCutOptions() != null && project.getCutOptions().isOptionPrice()
                && Arrays.stream(price).anyMatch(p -> p > 0);
        return new CuttingProblem(kerf, itemLength, demand, stockLength, avail, price, ids, offcut, unfittable, priceMode);
    }

    /** Ten sam problem z innym (resztkowym) popytem i dostępnością surowca. */
    public CuttingProblem residual(int[] demand, int[] available) {
        return new CuttingProblem(kerf, itemLength, demand.clone(), stockLength, available.clone(), stockPrice, stockId,
                stockOffcut, new int[itemLength.length], byPrice);
    }

    public int items() {
        return itemLength.length;
    }

    public int stocks() {
        return stockLength.length;
    }

    public boolean fits(int stock, int[] counts) {
        return weight(counts) <= stockCapacity[stock];
    }

    public long weight(int[] counts) {
        long w = 0;
        for (int i = 0; i < counts.length; i++) {
            w += counts[i] * itemWeight[i];
        }
        return w;
    }

    /** Odpad na pręcie (z rzazami) w jednostkach długości. */
    public double waste(int stock, int[] counts) {
        double used = 0;
        int pieces = 0;
        for (int i = 0; i < counts.length; i++) {
            used += counts[i] * itemLength[i];
            pieces += counts[i];
        }
        return stockLength[stock] - used - Math.max(0, pieces - 1) * kerf;
    }

    /** Koszt jednego pręta danego typu wg celu optymalizacji (koszt albo długość). */
    public double cost(int stock) {
        if (stockOffcut[stock]) {
            return 1e-3 * stockLength[stock]; // już zapłacone — prawie darmowe, ale krótsze wciąż lepsze
        }
        return byPrice ? stockPrice[stock] + 1e-6 * stockLength[stock] : stockLength[stock];
    }

    public boolean hasOffcuts() {
        for (boolean b : stockOffcut) {
            if (b) {
                return true;
            }
        }
        return false;
    }

    public static long units(double length) {
        return Math.round(length * SCALE);
    }

    private static double parse(String s) {
        if (s == null || s.isBlank()) {
            return 0;
        }
        try {
            return Double.parseDouble(s.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
