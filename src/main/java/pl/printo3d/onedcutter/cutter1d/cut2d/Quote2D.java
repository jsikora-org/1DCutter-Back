package pl.printo3d.onedcutter.cutter1d.cut2d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Options;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Part;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.PlacedPart;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Result;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Sheet;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.SheetLayout;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.UnplacedPart;

/**
 * Rozkrój z wyceną dla innych aplikacji (Woodworks): każdy materiał liczony osobno, z połówkami arkuszy i kosztem usług.
 * Hurtownia sprzedaje też pół arkusza, więc zamiast ostatniej całej płyty próbujemy jednej połówki (dwie to już cała płyta).
 */
public final class Quote2D {

    public static final int MAX_MATERIALS = 30;
    private static final double MAX_RATE = 1_000_000;

    private Quote2D() {
    }

    /** price = cena całego arkusza; halfPrice null = połowa ceny. length = wymiar wzdłuż słoju. */
    public record Material(String key, String name, Double length, Double width, Double price, Boolean allowHalf, Double halfPrice,
            Double bandingRate) {
    }

    /** bandingMm / grooveMm = długość okleiny i wręgów na jednej sztuce; edges = okleina na [długość, długość, szerokość, szerokość]. */
    public record QuotePart(String name, String material, Double length, Double width, Integer quantity, Boolean grain,
            List<Boolean> edges, List<List<Double>> outline, Double bandingMm, Double grooveMm) {
    }

    /** Stawki usług; metry = metry bieżące. shapePiece = dopłata za formatkę, która nie jest prostokątem, shapeMeter = za metr takiego cięcia. */
    public record Rates(Double cutMeter, Double sheet, Double piece, Double bandingMeter, Double grooveMeter, Double shapePiece,
            Double shapeMeter) {
    }

    public record Request(List<Material> materials, List<QuotePart> parts, Double kerf, Double trim, Rates rates) {
    }

    public record Costs(double boards, double cutting, double banding, double grooves, double shapes, double total) {
        Costs plus(Costs o) {
            return new Costs(money(boards + o.boards), money(cutting + o.cutting), money(banding + o.banding), money(grooves + o.grooves),
                    money(shapes + o.shapes), money(total + o.total));
        }
    }

    /** paidSheets = arkusze do zapłaty (połówka = 0,5). partIndex w sheets i unplaced wskazuje pozycję w zapytaniu. */
    public record MaterialQuote(String key, String name, List<SheetLayout> sheets, List<UnplacedPart> unplaced, int fullSheets,
            int halfSheets, double paidSheets, int pieces, double partsArea, double utilization, double cutMeters, double bandingMeters,
            double grooveMeters, int shapes, double shapeMeters, Costs costs) {
    }

    public record Quote(List<MaterialQuote> materials, Costs costs) {
    }

    public static Quote quote(Request in, long budgetMs) {
        validate(in);
        int runs = Math.max(1, in.materials().size()) * 4;
        long perRun = Math.max(60, Math.min(6000, budgetMs / runs));
        List<MaterialQuote> out = new ArrayList<>();
        Costs total = new Costs(0, 0, 0, 0, 0, 0);
        for (Material m : in.materials()) {
            List<Integer> index = new ArrayList<>();
            for (int i = 0; i < in.parts().size(); i++) {
                if (m.key().equals(in.parts().get(i).material())) {
                    index.add(i);
                }
            }
            if (index.isEmpty()) {
                continue;
            }
            MaterialQuote q = one(in, m, index, perRun);
            out.add(q);
            total = total.plus(q.costs());
        }
        return new Quote(out, total);
    }

    private static MaterialQuote one(Request in, Material m, List<Integer> index, long perRun) {
        List<Part> parts = index.stream().map(i -> part(in.parts().get(i))).toList();
        Options options = new Options(nz(in.kerf()), nz(in.trim()), true, "AUTO", false, 0d, false, 300d, 100d);
        Sheet full = new Sheet(m.name(), m.length(), m.width(), null, null, null, null);
        Result best = run(List.of(full), parts, options, perRun);
        int fulls = best.summary().sheets();
        int halves = 0;
        List<SheetLayout> sheets = best.sheets();
        if (Boolean.TRUE.equals(m.allowHalf()) && fulls > 0) {
            Sheet across = new Sheet(m.name() + " (połówka)", m.length() / 2, m.width(), null, null, 1, null);
            Sheet along = new Sheet(m.name() + " (połówka)", m.length(), m.width() / 2, null, null, 1, null);
            for (Sheet half : List.of(across, along)) {
                List<SheetLayout> tried = withHalf(full, half, best, parts, options, perRun);
                if (tried != null) {
                    sheets = tried;
                    halves = 1;
                    fulls--;
                    break;
                }
            }
        }

        double cutMeters = 0;
        double area = 0;
        double sheetArea = 0;
        for (SheetLayout s : sheets) {
            cutMeters += s.cuts() == null ? 0 : s.count() * s.cuts().stream().mapToDouble(c -> c.length()).sum() / 1000;
            area += s.count() * s.partsArea();
            sheetArea += s.count() * s.length() * s.width();
        }
        int[] missing = new int[parts.size()];
        best.unplaced().forEach(u -> missing[u.partIndex()] += u.count());
        int pieces = 0;
        int shapes = 0;
        double banding = 0;
        double grooves = 0;
        double shapeMeters = 0;
        for (int k = 0; k < parts.size(); k++) {
            QuotePart p = in.parts().get(index.get(k));
            int n = p.quantity() - missing[k];
            pieces += n;
            banding += n * nz(p.bandingMm()) / 1000;
            grooves += n * nz(p.grooveMm()) / 1000;
            if (p.outline() != null) {
                shapes += n;
                shapeMeters += n * shapedLength(p) / 1000;
            }
        }
        Rates r = in.rates() == null ? new Rates(null, null, null, null, null, null, null) : in.rates();
        double halfPrice = m.halfPrice() == null ? nz(m.price()) / 2 : m.halfPrice();
        double bandingRate = m.bandingRate() == null ? nz(r.bandingMeter()) : m.bandingRate();
        double boards = money(fulls * nz(m.price()) + halves * halfPrice);
        double cutting = money(cutMeters * nz(r.cutMeter()) + (fulls + halves) * nz(r.sheet()) + pieces * nz(r.piece()));
        double band = money(banding * bandingRate);
        double groove = money(grooves * nz(r.grooveMeter()));
        double shape = money(shapes * nz(r.shapePiece()) + shapeMeters * nz(r.shapeMeter()));
        Costs costs = new Costs(boards, cutting, band, groove, shape, money(boards + cutting + band + groove + shape));
        return new MaterialQuote(m.key(), m.name(), sheets.stream().map(s -> reindex(s, index)).toList(),
                best.unplaced().stream().map(u -> new UnplacedPart(index.get(u.partIndex()), u.name(), u.length(), u.width(), u.count(), u.reason())).toList(),
                fulls, halves, fulls + halves * 0.5, pieces, area, sheetArea > 0 ? area / sheetArea : 0, round(cutMeters), round(banding),
                round(grooves), shapes, round(shapeMeters), costs);
    }

    /**
     * O jedną całą płytę mniej i połówka: najpierw sama ostatnia płyta przełożona na połówkę, potem wszystko od nowa. null = nie wchodzi.
     * Porównujemy z liczbą nieułożonych w układzie z całych płyt, bo formatka większa od arkusza nie wejdzie w żadnym.
     */
    private static List<SheetLayout> withHalf(Sheet full, Sheet half, Result best, List<Part> parts, Options options, long perRun) {
        double halfArea = half.length() * half.width();
        SheetLayout emptiest = best.sheets().stream().min(java.util.Comparator.comparingDouble(SheetLayout::partsArea)).orElseThrow();
        if (emptiest.partsArea() <= halfArea) {
            List<Integer> which = new ArrayList<>();
            List<Part> few = new ArrayList<>();
            Set<Integer> seen = new HashSet<>();
            for (PlacedPart p : emptiest.parts()) {
                if (seen.add(p.partIndex())) {
                    int n = (int) emptiest.parts().stream().filter(x -> x.partIndex() == p.partIndex()).count();
                    which.add(p.partIndex());
                    few.add(withQuantity(parts.get(p.partIndex()), n));
                }
            }
            Result moved = run(List.of(half), few, options, perRun);
            if (moved.unplaced().isEmpty()) {
                List<SheetLayout> out = new ArrayList<>();
                for (SheetLayout s : best.sheets()) {
                    if (s != emptiest) {
                        out.add(s);
                    } else if (s.count() > 1) {
                        out.add(new SheetLayout(s.stockIndex(), s.name(), s.length(), s.width(), s.trim(), s.count() - 1, s.parts(), s.cuts(),
                                s.offcuts(), s.partsArea(), s.utilization()));
                    }
                }
                moved.sheets().forEach(s -> out.add(reindex(s, which)));
                return out;
            }
        }
        int fulls = best.summary().sheets();
        if (fulls < 2 || best.summary().partsArea() > (fulls - 0.5) * full.length() * full.width()) {
            return null;
        }
        Sheet limited = new Sheet(full.name(), full.length(), full.width(), null, null, fulls - 1, null);
        Result again = run(List.of(limited, half), parts, options, perRun);
        return left(again) <= left(best) ? again.sheets() : null;
    }

    private static int left(Result r) {
        return r.unplaced().stream().mapToInt(UnplacedPart::count).sum();
    }

    private static Result run(List<Sheet> sheets, List<Part> parts, Options options, long ms) {
        return Optimizer2D.optimize(new Model2D.Input(sheets, parts, options), System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(ms),
                tries(parts));
    }

    /**
     * Cena nie może się zmieniać przy każdym otwarciu wyceny, więc szukanie kończy liczba prób, a nie zegar (ten jest tylko bezpiecznikiem).
     * Jedna próba układa wszystkie formatki, stąd mniej prób dla większych zleceń.
     */
    private static int tries(List<Part> parts) {
        long pieces = parts.stream().mapToLong(Part::quantity).sum();
        return (int) Math.max(30, Math.min(20_000, 60_000_000 / Math.max(1, pieces * pieces)));
    }

    private static SheetLayout reindex(SheetLayout s, List<Integer> index) {
        return new SheetLayout(s.stockIndex(), s.name(), s.length(), s.width(), s.trim(), s.count(),
                s.parts().stream().map(p -> new PlacedPart(index.get(p.partIndex()), p.name(), p.x(), p.y(), p.length(), p.width(), p.rotated())).toList(),
                s.cuts(), s.offcuts(), s.partsArea(), s.utilization());
    }

    private static Part part(QuotePart p) {
        List<Boolean> e = p.edges() == null || p.edges().size() != 4 ? List.of(false, false, false, false) : p.edges();
        return new Part(p.name(), p.length(), p.width(), null, null, p.quantity(), p.grain(), e.get(0), e.get(1), e.get(2), e.get(3), p.outline());
    }

    private static Part withQuantity(Part p, int n) {
        return new Part(p.name(), p.length(), p.width(), p.thickness(), p.material(), n, p.grain(), p.edgeL1(), p.edgeL2(), p.edgeW1(),
                p.edgeW2(), p.outline());
    }

    /** Krawędzie, których nie zrobi prosty rozkrój: te, które nie leżą na boku prostokąta formatki. */
    static double shapedLength(QuotePart p) {
        double sum = 0;
        int n = p.outline().size();
        for (int i = 0; i < n; i++) {
            List<Double> a = p.outline().get(i);
            List<Double> b = p.outline().get((i + 1) % n);
            boolean onSide = same(a.get(0), b.get(0)) && (same(a.get(0), 0) || same(a.get(0), p.length()))
                    || same(a.get(1), b.get(1)) && (same(a.get(1), 0) || same(a.get(1), p.width()));
            if (!onSide) {
                sum += Math.hypot(a.get(0) - b.get(0), a.get(1) - b.get(1));
            }
        }
        return sum;
    }

    private static boolean same(double a, double b) {
        return Math.abs(a - b) < 0.5;
    }

    private static void validate(Request in) {
        if (in == null || in.materials() == null || in.materials().isEmpty() || in.parts() == null || in.parts().isEmpty()) {
            throw new InvalidInputException("Brak płyt albo formatek do rozkroju.");
        }
        if (in.materials().size() > MAX_MATERIALS || in.parts().size() > Optimizer2D.MAX_PART_ROWS) {
            throw new InvalidInputException("Za dużo danych: maks. " + MAX_MATERIALS + " płyt i " + Optimizer2D.MAX_PART_ROWS + " pozycji formatek.");
        }
        Set<String> keys = new HashSet<>();
        for (Material m : in.materials()) {
            if (m == null || m.key() == null || m.name() == null || !keys.add(m.key())) {
                throw new InvalidInputException("Każda płyta musi mieć nazwę i własny klucz.");
            }
            rates(m.price(), m.halfPrice(), m.bandingRate());
        }
        long pieces = 0;
        for (QuotePart p : in.parts()) {
            if (p == null || !keys.contains(p.material())) {
                throw new InvalidInputException("Formatka bez płyty: " + (p == null ? "" : p.name()));
            }
            pieces += p.quantity() == null ? 0 : p.quantity();
            rates(p.bandingMm(), p.grooveMm());
        }
        if (pieces > Optimizer2D.MAX_PIECES) {
            throw new InvalidInputException("Maksymalnie " + Optimizer2D.MAX_PIECES + " formatek łącznie.");
        }
        Rates r = in.rates();
        if (r != null) {
            rates(r.cutMeter(), r.sheet(), r.piece(), r.bandingMeter(), r.grooveMeter(), r.shapePiece(), r.shapeMeter());
        }
    }

    private static void rates(Double... values) {
        for (Double v : values) {
            if (v != null && !(v >= 0 && v <= MAX_RATE)) {
                throw new InvalidInputException("Ceny i stawki nie mogą być ujemne.");
            }
        }
    }

    private static double nz(Double v) {
        return v == null ? 0 : v;
    }

    private static double money(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
