package pl.printo3d.onedcutter.cutter1d.cut2d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.function.Function;

import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Cut;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Input;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Offcut;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Options;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Part;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.PlacedPart;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Result;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Sheet;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.SheetLayout;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.StockUsage;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Summary;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.UnplacedPart;

/**
 * Rozkrój 2D: płyta po płycie. Dla każdej kolejnej płyty (i każdego rozmiaru płyty z dostępnych) pakujemy
 * pozostałe formatki wieloma strategiami (kolejność × reguła dopasowania × reguła podziału) i bierzemy
 * ułożenie z największym wykorzystaniem płyty (albo najlepszym m²/zł przy kosztach). Gdy kilka rozmiarów
 * mieści całą resztę — bierzemy najmniejszy/najtańszy. Do końca budżetu czasu: losowe zaburzenia kolejności
 * i strategii (ziarno stałe — te same dane dają ten sam wynik). Gdy na płytę weszło wszystko, wygrywa układ
 * z największą resztką w jednym kawałku.
 */
public final class Optimizer2D {

    /** 0,1 mm */
    static final int SCALE = 10;
    public static final int MAX_SHEET_TYPES = 30;
    public static final int MAX_PART_ROWS = 500;
    public static final int MAX_PIECES = 5000;
    static final double MAX_DIMENSION = 100_000;
    static final int MAX_OUTLINE_POINTS = 200;
    private static final int UNLIMITED = 10_000;

    private final Input input;
    private final Options opt;
    private final int kerf;
    private final int trim;
    private final boolean guillotine;
    private final String firstCut;
    private final boolean byPrice;
    private final long deadline;
    private final int maxTries;
    private final Random random = new Random(42);

    /** Wymiary do cięcia (po ew. odjęciu okleiny), w jednostkach SCALE. */
    private final int[] partLen;
    private final int[] partWid;

    private Optimizer2D(Input input, long deadlineNanos, int maxTries) {
        this.maxTries = maxTries;
        this.input = input;
        this.opt = input.options() != null ? input.options()
                : new Options(0d, 0d, true, "AUTO", false, 0d, false, 0d, 0d);
        this.kerf = units(nz(opt.kerf()));
        this.trim = units(nz(opt.trim()));
        this.guillotine = opt.guillotine() == null || opt.guillotine();
        this.firstCut = opt.firstCut() == null ? "AUTO" : opt.firstCut().toUpperCase(Locale.ROOT);
        this.byPrice = Boolean.TRUE.equals(opt.price()) && input.sheets().stream().anyMatch(s -> nz(s.price()) > 0);
        this.deadline = deadlineNanos;
        int n = input.parts().size();
        partLen = new int[n];
        partWid = new int[n];
        double edge = Boolean.TRUE.equals(opt.subtractEdge()) ? nz(opt.edgeThickness()) : 0;
        for (int i = 0; i < n; i++) {
            Part p = input.parts().get(i);
            int shortEdges = bool(p.edgeW1()) + bool(p.edgeW2());
            int longEdges = bool(p.edgeL1()) + bool(p.edgeL2());
            partLen[i] = units(p.length() - edge * shortEdges);
            partWid[i] = units(p.width() - edge * longEdges);
        }
    }

    public static Result optimize(Input input, long deadlineNanos) {
        return optimize(input, deadlineNanos, 20_000);
    }

    /** maxTries = ile zaburzeń na płytę. Mała liczba kończy przed czasem, więc wynik nie zależy od obciążenia serwera. */
    static Result optimize(Input input, long deadlineNanos, int maxTries) {
        validate(input);
        return new Optimizer2D(input, deadlineNanos, maxTries).run();
    }

    // ------------------------------------------------------------------ walidacja

    static void validate(Input in) {
        if (in == null || in.sheets() == null || in.sheets().isEmpty()) {
            throw new InvalidInputException("Dodaj przynajmniej jedną płytę.");
        }
        if (in.parts() == null || in.parts().isEmpty()) {
            throw new InvalidInputException("Dodaj przynajmniej jedną formatkę.");
        }
        if (in.sheets().size() > MAX_SHEET_TYPES) {
            throw new InvalidInputException("Maksymalnie " + MAX_SHEET_TYPES + " rodzajów płyt.");
        }
        if (in.parts().size() > MAX_PART_ROWS) {
            throw new InvalidInputException("Maksymalnie " + MAX_PART_ROWS + " pozycji formatek.");
        }
        long pieces = 0;
        for (Sheet s : in.sheets()) {
            checkDim(s.length(), "Długość płyty");
            checkDim(s.width(), "Szerokość płyty");
            if (s.quantity() != null && s.quantity() < 0) {
                throw new InvalidInputException("Ilość płyt nie może być ujemna.");
            }
        }
        for (Part p : in.parts()) {
            checkDim(p.length(), "Długość formatki");
            checkDim(p.width(), "Szerokość formatki");
            if (p.quantity() == null || p.quantity() < 1) {
                throw new InvalidInputException("Ilość formatek musi być większa od zera.");
            }
            checkOutline(p.outline());
            pieces += p.quantity();
        }
        if (pieces > MAX_PIECES) {
            throw new InvalidInputException("Maksymalnie " + MAX_PIECES + " formatek łącznie.");
        }
        Options o = in.options();
        if (o != null && (nz(o.kerf()) < 0 || nz(o.kerf()) > 50 || nz(o.trim()) < 0 || nz(o.trim()) > 200
                || nz(o.edgeThickness()) < 0 || nz(o.edgeThickness()) > 10)) {
            throw new InvalidInputException("Nieprawidłowe ustawienia (rzaz 0–50, obrzeże 0–200, okleina 0–10).");
        }
    }

    private static void checkOutline(List<List<Double>> outline) {
        if (outline == null) {
            return;
        }
        if (outline.size() < 3 || outline.size() > MAX_OUTLINE_POINTS || outline.stream().anyMatch(c -> c == null || c.size() != 2
                || c.stream().anyMatch(v -> v == null || !(v >= 0) || v > MAX_DIMENSION))) {
            throw new InvalidInputException("Nieprawidłowy kształt formatki.");
        }
    }

    private static void checkDim(Double v, String what) {
        if (v == null || !(v > 0) || v > MAX_DIMENSION) {
            throw new InvalidInputException(what + " musi być większa od zera (maks. " + (int) MAX_DIMENSION + ").");
        }
    }

    // ------------------------------------------------------------------ główna pętla

    private record Layout(int stock, Packers.Packing packing, List<Packers.Item> order, int strategy) {
    }

    private Result run() {
        long started = System.nanoTime();
        List<Sheet> sheets = input.sheets();
        int s = sheets.size();
        int[] avail = new int[s];
        int[] binW = new int[s];
        int[] binH = new int[s];
        for (int j = 0; j < s; j++) {
            Sheet sh = sheets.get(j);
            avail[j] = sh.quantity() == null ? UNLIMITED : sh.quantity();
            binW[j] = units(sh.length()) - 2 * trim + kerf;
            binH[j] = units(sh.width()) - 2 * trim + kerf;
        }

        // elementy + formatki, których nie da się położyć na żadnej płycie
        List<Packers.Item> remaining = new ArrayList<>();
        Map<Integer, String> unplaceableReason = new LinkedHashMap<>();
        int id = 0;
        for (int i = 0; i < input.parts().size(); i++) {
            Part p = input.parts().get(i);
            boolean canRotate = !Boolean.TRUE.equals(p.grain());
            int w = partLen[i] + kerf;
            int h = partWid[i] + kerf;
            String reason = null;
            if (partLen[i] <= 0 || partWid[i] <= 0) {
                reason = "Po odjęciu okleiny wymiar ≤ 0";
            } else {
                boolean compatible = false;
                boolean fits = false;
                for (int j = 0; j < s; j++) {
                    if (!compatible(p, sheets.get(j))) {
                        continue;
                    }
                    compatible = true;
                    fits |= (w <= binW[j] && h <= binH[j]) || (canRotate && h <= binW[j] && w <= binH[j]);
                }
                if (!compatible) {
                    reason = "Brak płyty z tym materiałem/grubością";
                } else if (!fits) {
                    reason = canRotate ? "Większa niż płyta" : "Większa niż płyta (słój blokuje obrót)";
                }
            }
            if (reason != null) {
                unplaceableReason.put(i, reason);
                continue;
            }
            for (int k = 0; k < p.quantity(); k++) {
                remaining.add(new Packers.Item(id++, i, w, h, canRotate));
            }
        }

        List<Layout> layouts = new ArrayList<>();
        int totalPieces = remaining.size();
        while (!remaining.isEmpty()) {
            Layout best = null;
            double bestScore = -1;
            Layout bestComplete = null;
            double bestCompleteCost = Double.MAX_VALUE;
            Layout bestOffcut = null;
            for (int j = 0; j < s; j++) {
                if (avail[j] <= 0) {
                    continue;
                }
                Sheet sheet = sheets.get(j);
                List<Packers.Item> eligible = remaining.stream()
                        .filter(it -> compatible(input.parts().get(it.part()), sheet)).toList();
                if (eligible.isEmpty()) {
                    continue;
                }
                Layout l = bestLayout(j, eligible, binW[j], binH[j]);
                if (l.packing().placed().isEmpty()) {
                    continue;
                }
                if (Boolean.TRUE.equals(sheet.offcut())) {
                    // resztki z magazynu najpierw: największa ułożona powierzchnia
                    if (bestOffcut == null || l.packing().area() > bestOffcut.packing().area()) {
                        bestOffcut = l;
                    }
                    continue;
                }
                double sheetCost = byPrice ? nz(sheet.price()) + 1e-6 * area(sheet) : area(sheet);
                double score = byPrice ? l.packing().area() / Math.max(sheetCost, 1e-9) : l.packing().area() / (double) ((long) binW[j] * binH[j]);
                if (score > bestScore) {
                    bestScore = score;
                    best = l;
                }
                // mieści wszystkie pasujące — kandydat na "ostatnią" płytę tej grupy: najmniejsza/najtańsza
                if (l.packing().placed().size() == eligible.size() && sheetCost < bestCompleteCost) {
                    bestCompleteCost = sheetCost;
                    bestComplete = l;
                }
            }
            if (best == null && bestOffcut == null) {
                break; // brak płyt
            }
            Layout chosen = bestOffcut != null ? bestOffcut
                    : bestComplete != null && sameGroup(bestComplete, best) ? bestComplete : best;
            chosen = improve(chosen, remaining, binW[chosen.stock()], binH[chosen.stock()], totalPieces);
            layouts.add(chosen);
            avail[chosen.stock()]--;
            java.util.Set<Integer> used = new java.util.HashSet<>();
            chosen.packing().placed().forEach(p -> used.add(p.item().id()));
            remaining.removeIf(it -> used.contains(it.id()));
        }

        return buildResult(layouts, remaining, unplaceableReason, binW, binH, avail, started);
    }

    /** Ta sama grupa materiałowa (pakują te same formatki) — tylko wtedy podmieniamy na mniejszą płytę. */
    private boolean sameGroup(Layout a, Layout b) {
        Sheet sa = input.sheets().get(a.stock());
        Sheet sb = input.sheets().get(b.stock());
        return Objects.equals(norm(sa.material()), norm(sb.material())) && Objects.equals(sa.thickness(), sb.thickness());
    }

    // ------------------------------------------------------------------ strategie

    private static final List<Comparator<Packers.Item>> ORDERS = List.of(
            Comparator.comparingLong((Packers.Item i) -> -i.area()),
            Comparator.comparingInt((Packers.Item i) -> -Math.max(i.w(), i.h())).thenComparingLong(i -> -i.area()),
            Comparator.comparingInt((Packers.Item i) -> -(i.w() + i.h())),
            Comparator.comparingInt((Packers.Item i) -> -i.w()).thenComparingInt(i -> -i.h()),
            Comparator.comparingInt((Packers.Item i) -> -i.h()).thenComparingInt(i -> -i.w()),
            Comparator.comparingInt((Packers.Item i) -> -Math.min(i.w(), i.h())).thenComparingLong(i -> -i.area()));

    private List<Function<List<Packers.Item>, Packers.Packing>> strategies(int bw, int bh) {
        List<Function<List<Packers.Item>, Packers.Packing>> list = new ArrayList<>();
        if (guillotine) {
            List<Packers.Split> splits = switch (firstCut) {
                case "LENGTH" -> List.of(Packers.Split.HORIZONTAL);
                case "WIDTH" -> List.of(Packers.Split.VERTICAL);
                default -> List.of(Packers.Split.values());
            };
            for (Packers.Fit fit : List.of(Packers.Fit.BEST_AREA, Packers.Fit.BEST_SHORT_SIDE, Packers.Fit.BEST_LONG_SIDE)) {
                for (Packers.Split split : splits) {
                    list.add(order -> Packers.guillotine(order, bw, bh, fit, split));
                }
            }
        } else {
            for (Packers.Fit fit : Packers.Fit.values()) {
                list.add(order -> Packers.maxRects(order, bw, bh, fit));
            }
        }
        return list;
    }

    private Layout bestLayout(int stock, List<Packers.Item> items, int bw, int bh) {
        var strategies = strategies(bw, bh);
        Layout best = null;
        for (Comparator<Packers.Item> cmp : ORDERS) {
            List<Packers.Item> order = items.stream().sorted(cmp).toList();
            for (int k = 0; k < strategies.size(); k++) {
                Packers.Packing p = strategies.get(k).apply(order);
                if (best == null || better(p, best.packing(), order.size())) {
                    best = new Layout(stock, p, order, k);
                }
            }
        }
        return best;
    }

    /**
     * Losowe zaburzenia kolejności i czasem inna strategia, w przydzielonym wycinku czasu. Dalej idziemy od każdego układu
     * nie gorszego od bieżącego, bo same poprawy utykały na pierwszym dobrym i gubiły np. połówkę arkusza.
     */
    private Layout improve(Layout layout, List<Packers.Item> remaining, int bw, int bh, int totalPieces) {
        long now = System.nanoTime();
        if (now >= deadline || layout.order().size() < 3) {
            return layout;
        }
        // wycinek czasu proporcjonalny do udziału tej płyty w liczbie formatek
        double share = Math.max(0.1, layout.packing().placed().size() / (double) Math.max(1, remaining.size()));
        long until = Math.min(deadline, now + (long) ((deadline - now) * Math.min(1, share)));
        var strategies = strategies(bw, bh);
        int pieces = layout.order().size();
        Layout best = layout;
        Layout current = layout;
        for (int iter = 0; iter < maxTries && System.nanoTime() < until; iter++) {
            List<Packers.Item> candidate = new ArrayList<>(current.order());
            int moves = 1 + random.nextInt(3);
            for (int k = 0; k < moves; k++) {
                int a = random.nextInt(pieces);
                int b = random.nextInt(pieces);
                if (random.nextBoolean()) {
                    java.util.Collections.swap(candidate, a, b);
                } else {
                    candidate.add(b, candidate.remove(a));
                }
            }
            int strategy = random.nextInt(4) == 0 ? random.nextInt(strategies.size()) : current.strategy();
            Packers.Packing p = strategies.get(strategy).apply(candidate);
            if (p.area() >= current.packing().area()) {
                current = new Layout(layout.stock(), p, candidate, strategy);
            }
            if (better(p, best.packing(), pieces)) {
                best = new Layout(layout.stock(), p, candidate, strategy);
            }
        }
        return best;
    }

    /**
     * pieces = ile formatek było do ułożenia. Resztka rozstrzyga dopiero, gdy weszły wszystkie: na pełnych płytach
     * różnicowałaby tylko układy, które bez tego są identyczne i tnie się je razem.
     */
    private static boolean better(Packers.Packing a, Packers.Packing b, int pieces) {
        if (a.area() != b.area()) {
            return a.area() > b.area();
        }
        if (a.placed().size() != b.placed().size()) {
            return a.placed().size() > b.placed().size();
        }
        return a.placed().size() == pieces && a.biggestFree() > b.biggestFree();
    }

    // ------------------------------------------------------------------ wynik

    private Result buildResult(List<Layout> layouts, List<Packers.Item> left, Map<Integer, String> unplaceable,
            int[] binW, int[] binH, int[] availLeft, long started) {
        List<Sheet> sheets = input.sheets();
        double minL = nz(opt.minOffcutLength());
        double minW = nz(opt.minOffcutWidth());

        Map<String, SheetLayout> grouped = new LinkedHashMap<>();
        int cutCount = 0;
        double cutLength = 0;
        double partsArea = 0;
        double sheetArea = 0;
        double usableOffcuts = 0;
        double edgeBanding = 0;
        boolean allGuillotine = true;

        for (Layout l : layouts) {
            Sheet sheet = sheets.get(l.stock());
            List<Packers.Placed> placed = l.packing().placed();
            List<PlacedPart> parts = new ArrayList<>();
            double area = 0;
            for (Packers.Placed p : placed) {
                Part part = input.parts().get(p.item().part());
                double len = real(p.w() - kerf);
                double wid = real(p.h() - kerf);
                parts.add(new PlacedPart(p.item().part(), part.name(), real(trim + p.x()), real(trim + p.y()), len, wid, p.rotated()));
                area += len * wid;
                edgeBanding += (bool(part.edgeL1()) + bool(part.edgeL2())) * part.length()
                        + (bool(part.edgeW1()) + bool(part.edgeW2())) * part.width();
            }
            parts.sort(Comparator.comparingDouble(PlacedPart::y).thenComparingDouble(PlacedPart::x));

            var dec = cutPlan(placed, binW[l.stock()], binH[l.stock()]);
            List<Cut> cuts = null;
            List<Offcut> offcuts = new ArrayList<>();
            if (dec != null) {
                cuts = new ArrayList<>();
                int order = 1;
                for (var c : dec.cuts()) {
                    // linia cięcia = środek rzazu, który jest ostatnim "kerf" przed pozycją c
                    double pos = real(trim + c.pos()) - real(kerf) / 2;
                    double from = real(trim + c.from());
                    double to = Math.min(real(trim + c.from() + c.span()), (c.horizontal() ? sheet.length() : sheet.width()) - real(trim));
                    cuts.add(c.horizontal() ? new Cut(order++, from, pos, to, pos, to - from)
                            : new Cut(order++, pos, from, pos, to, to - from));
                }
                for (var e : dec.empty()) {
                    double x = real(trim + e.x());
                    double y = real(trim + e.y());
                    double w = Math.min(real(e.w()), sheet.length() - real(trim) - x);
                    double h = Math.min(real(e.h()), sheet.width() - real(trim) - y);
                    if (w <= 0 || h <= 0) {
                        continue;
                    }
                    boolean usable = Math.max(w, h) >= minL && Math.min(w, h) >= minW && (minL > 0 || minW > 0);
                    offcuts.add(new Offcut(x, y, w, h, usable));
                }
            } else {
                allGuillotine = false;
            }

            double sa = area(sheet);
            String key = l.stock() + "|" + parts;
            SheetLayout existing = grouped.get(key);
            if (existing != null) {
                grouped.put(key, new SheetLayout(existing.stockIndex(), existing.name(), existing.length(), existing.width(),
                        existing.trim(), existing.count() + 1, existing.parts(), existing.cuts(), existing.offcuts(),
                        existing.partsArea(), existing.utilization()));
            } else {
                grouped.put(key, new SheetLayout(l.stock(), sheet.name(), sheet.length(), sheet.width(), real(trim), 1, parts,
                        cuts, offcuts, area, sa > 0 ? area / sa : 0));
            }
            partsArea += area;
            sheetArea += sa;
            if (cuts != null) {
                cutCount += cuts.size();
                cutLength += cuts.stream().mapToDouble(Cut::length).sum();
            }
            usableOffcuts += offcuts.stream().filter(Offcut::usable).mapToDouble(o -> o.length() * o.width()).sum();
        }

        List<SheetLayout> sheetLayouts = new ArrayList<>(grouped.values());
        sheetLayouts.sort(Comparator.comparingInt(SheetLayout::count).reversed().thenComparingDouble(l -> -l.utilization()));

        // niezmieszczone: z braku płyt + niepasujące
        Map<Integer, Integer> leftCount = new LinkedHashMap<>();
        for (Packers.Item it : left) {
            leftCount.merge(it.part(), 1, Integer::sum);
        }
        List<UnplacedPart> unplaced = new ArrayList<>();
        unplaceable.forEach((i, reason) -> {
            Part p = input.parts().get(i);
            unplaced.add(new UnplacedPart(i, p.name(), p.length(), p.width(), p.quantity(), reason));
        });
        leftCount.forEach((i, c) -> {
            Part p = input.parts().get(i);
            unplaced.add(new UnplacedPart(i, p.name(), p.length(), p.width(), c, "Za mało płyt"));
        });

        List<StockUsage> stock = new ArrayList<>();
        double cost = 0;
        for (int j = 0; j < sheets.size(); j++) {
            Sheet sh = sheets.get(j);
            final int jj = j;
            int used = (int) layouts.stream().filter(l -> l.stock() == jj).count();
            double c = used * nz(sh.price());
            cost += c;
            stock.add(new StockUsage(j, sh.name(), sh.length(), sh.width(), used, sh.quantity(), c));
        }

        int placedPieces = layouts.stream().mapToInt(l -> l.packing().placed().size()).sum();
        Summary summary = new Summary(layouts.size(), placedPieces, sheetArea, partsArea,
                sheetArea > 0 ? partsArea / sheetArea : 0, sheetArea - partsArea, usableOffcuts, cost, cutCount, cutLength,
                edgeBanding, guillotine && allGuillotine, (System.nanoTime() - started) / 1_000_000);
        return new Result(sheetLayouts, unplaced, stock, summary);
    }

    /** Kolejność cięć. Przy AUTO pierwsze cięcie wybieramy tak, żeby największa resztka została w jednym kawałku. */
    private GuillotineDecomposition.Decomposition cutPlan(List<Packers.Placed> placed, int w, int h) {
        var first = GuillotineDecomposition.of(placed, w, h, !"WIDTH".equals(firstCut));
        if (first == null || "WIDTH".equals(firstCut) || "LENGTH".equals(firstCut)) {
            return first;
        }
        var other = GuillotineDecomposition.of(placed, w, h, false);
        return other != null && biggestEmpty(other) > biggestEmpty(first) ? other : first;
    }

    private static long biggestEmpty(GuillotineDecomposition.Decomposition d) {
        return d.empty().stream().mapToLong(e -> (long) e.w() * e.h()).max().orElse(0);
    }

    // ------------------------------------------------------------------ pomocnicze

    static boolean compatible(Part p, Sheet s) {
        String pm = norm(p.material());
        String sm = norm(s.material());
        boolean material = pm == null || sm == null || pm.equals(sm);
        boolean thickness = p.thickness() == null || p.thickness() <= 0 || s.thickness() == null || s.thickness() <= 0
                || Math.abs(p.thickness() - s.thickness()) < 1e-6;
        return material && thickness;
    }

    private static String norm(String s) {
        return s == null || s.isBlank() ? null : s.trim().toLowerCase(Locale.ROOT);
    }

    private static double area(Sheet s) {
        return s.length() * s.width();
    }

    static int units(double mm) {
        return (int) Math.round(mm * SCALE);
    }

    static double real(int units) {
        return units / (double) SCALE;
    }

    private static double nz(Double d) {
        return d == null ? 0 : d;
    }

    private static int bool(Boolean b) {
        return Boolean.TRUE.equals(b) ? 1 : 0;
    }
}
