package pl.printo3d.onedcutter.cutter1d.cut2d;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Input;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Options;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Part;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.PlacedPart;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Result;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.Sheet;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D.SheetLayout;

class Optimizer2DTest {

    private static final long SECOND = 1_000_000_000L;

    // ------------------------------------------------------------ poprawność

    @Test
    void random_instances_produce_valid_guillotine_layouts() {
        Random rnd = new Random(7);
        for (int round = 0; round < 15; round++) {
            List<Part> parts = new ArrayList<>();
            for (int i = 0; i < 1 + rnd.nextInt(12); i++) {
                parts.add(part("P" + i, 100 + rnd.nextInt(1500), 50 + rnd.nextInt(700), 1 + rnd.nextInt(6), rnd.nextBoolean()));
            }
            double kerf = rnd.nextInt(6);
            double trim = rnd.nextInt(15);
            Input in = new Input(List.of(sheet(2800, 2070, 50), sheet(2070, 1400, 20)), parts, options(kerf, trim, true, "AUTO"));
            Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND / 2);
            assertValid(in, r);
            assertThat(r.summary().guillotine()).isTrue();
            r.sheets().forEach(s -> assertThat(s.cuts()).as("układ gilotynowy ma listę cięć").isNotNull());
        }
    }

    @Test
    void free_mode_layouts_are_valid() {
        Input in = new Input(List.of(sheet(2440, 1220, 20)),
                List.of(part("A", 800, 600, 7, false), part("B", 450, 300, 13, false), part("C", 1200, 200, 5, true)),
                options(3, 5, false, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND / 2);
        assertValid(in, r);
    }

    @Test
    void shaped_part_is_placed_as_its_rectangle_and_a_broken_outline_is_rejected() {
        List<List<Double>> corner = List.of(List.of(0d, 0d), List.of(600d, 0d), List.of(600d, 200d), List.of(300d, 400d), List.of(0d, 400d));
        Input in = new Input(List.of(sheet(2000, 1000, 5)), List.of(shaped(corner)), options(3, 5, true, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND / 2);
        assertValid(in, r);
        assertThat(r.summary().parts()).isEqualTo(2);
        for (List<List<Double>> bad : List.of(List.of(List.of(0d, 0d), List.of(1d, 1d)), List.of(List.of(0d, 0d), List.of(1d), List.of(2d, 2d)),
                List.of(List.of(0d, 0d), List.of(-5d, 1d), List.of(2d, 2d)))) {
            Input broken = new Input(in.sheets(), List.of(shaped(bad)), in.options());
            assertThatThrownBy(() -> Optimizer2D.optimize(broken, System.nanoTime() + SECOND)).hasMessageContaining("kształt");
        }
    }

    private static Part shaped(List<List<Double>> outline) {
        return new Part("Wieniec", 600d, 400d, null, null, 2, false, false, false, false, false, outline);
    }

    @Test
    void perfect_fit_uses_one_sheet_completely() {
        // 4 × 1000×500 na 2000×1000 bez rzazu i obrzeża = 100%
        Input in = new Input(List.of(sheet(2000, 1000, 5)), List.of(part("A", 1000, 500, 4, false)), options(0, 0, true, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND);
        assertThat(r.summary().sheets()).isEqualTo(1);
        assertThat(r.summary().utilization()).isCloseTo(1.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(r.unplaced()).isEmpty();
    }

    @Test
    void kerf_is_respected_at_the_limit() {
        // 2 × 1000 + rzaz 4 = 2004 > 2000 -> nie mieszczą się obok siebie po długości; z 2004 już tak
        Input tight = new Input(List.of(sheet(2000, 500, 5)), List.of(part("A", 1000, 500, 2, true)), options(4, 0, true, "AUTO"));
        assertThat(Optimizer2D.optimize(tight, System.nanoTime() + SECOND).summary().sheets()).isEqualTo(2);
        Input ok = new Input(List.of(sheet(2004, 500, 5)), List.of(part("A", 1000, 500, 2, true)), options(4, 0, true, "AUTO"));
        assertThat(Optimizer2D.optimize(ok, System.nanoTime() + SECOND).summary().sheets()).isEqualTo(1);
    }

    @Test
    void grain_blocks_rotation() {
        // formatka 500×1500 na płycie 2000×1000: mieści się tylko po obrocie
        Input grain = new Input(List.of(sheet(2000, 1000, 5)), List.of(part("A", 500, 1500, 1, true)), options(0, 0, true, "AUTO"));
        Result r = Optimizer2D.optimize(grain, System.nanoTime() + SECOND);
        assertThat(r.unplaced()).hasSize(1);
        assertThat(r.unplaced().get(0).reason()).contains("słój");

        Input free = new Input(List.of(sheet(2000, 1000, 5)), List.of(part("A", 500, 1500, 1, false)), options(0, 0, true, "AUTO"));
        Result r2 = Optimizer2D.optimize(free, System.nanoTime() + SECOND);
        assertThat(r2.unplaced()).isEmpty();
        assertThat(r2.sheets().get(0).parts().get(0).rotated()).isTrue();
    }

    @Test
    void parts_go_only_to_matching_material_and_thickness() {
        Sheet white = new Sheet("Biała 18", 2800d, 2070d, 18d, "biała", 5, 0d);
        Sheet hdf = new Sheet("HDF 3", 2800d, 2070d, 3d, "hdf", 5, 0d);
        List<Part> parts = List.of(
                new Part("Bok", 720d, 560d, 18d, "Biała", 4, false, false, false, false, false),
                new Part("Plecy", 716d, 596d, 3d, "HDF", 2, false, false, false, false, false),
                new Part("Szuflada", 500d, 400d, 12d, "sklejka", 1, false, false, false, false, false));
        Result r = Optimizer2D.optimize(new Input(List.of(white, hdf), parts, options(4, 10, true, "AUTO")), System.nanoTime() + SECOND);
        for (SheetLayout s : r.sheets()) {
            for (PlacedPart p : s.parts()) {
                String partMaterial = parts.get(p.partIndex()).material().toLowerCase();
                String sheetMaterial = (s.stockIndex() == 0 ? white : hdf).material();
                assertThat(partMaterial).isEqualTo(sheetMaterial);
            }
        }
        assertThat(r.unplaced()).singleElement().satisfies(u -> assertThat(u.reason()).contains("materiałem"));
    }

    @Test
    void not_enough_sheets_reports_missing_parts() {
        Input in = new Input(List.of(sheet(1000, 1000, 1)), List.of(part("A", 600, 600, 3, false)), options(0, 0, true, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND);
        assertThat(r.summary().parts()).isEqualTo(1);
        assertThat(r.unplaced()).singleElement().satisfies(u -> {
            assertThat(u.count()).isEqualTo(2);
            assertThat(u.reason()).isEqualTo("Za mało płyt");
        });
    }

    @Test
    void last_sheet_uses_the_smallest_sufficient_size() {
        // jedna mała formatka: powinna trafić na mniejszą płytę, nie na 2800×2070
        Input in = new Input(List.of(sheet(2800, 2070, 5), sheet(1000, 600, 5)), List.of(part("A", 500, 400, 1, false)),
                options(4, 10, true, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND);
        assertThat(r.sheets()).singleElement().satisfies(s -> assertThat(s.stockIndex()).isEqualTo(1));
    }

    @Test
    void identical_sheets_are_grouped() {
        Input in = new Input(List.of(sheet(2000, 1000, 10)), List.of(part("A", 1000, 1000, 6, false)), options(0, 0, true, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND);
        assertThat(r.sheets()).singleElement().satisfies(s -> assertThat(s.count()).isEqualTo(3));
        assertThat(r.summary().sheets()).isEqualTo(3);
    }

    @Test
    void first_cut_along_length_starts_with_horizontal_full_width_cuts() {
        Input in = new Input(List.of(sheet(2800, 2070, 5)), List.of(part("A", 700, 500, 6, false), part("B", 900, 300, 4, false)),
                options(4, 0, true, "LENGTH"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND);
        Model2D.Cut first = r.sheets().get(0).cuts().get(0);
        assertThat(first.y1()).isEqualTo(first.y2()); // poziome
        assertThat(first.length()).isGreaterThan(2700);  // przez całą płytę
    }

    @Test
    void edge_banding_can_be_subtracted_and_is_summed() {
        Part p = new Part("Front", 500d, 400d, null, null, 1, false, true, true, true, true);
        Options o = new Options(0d, 0d, true, "AUTO", false, 1d, true, 0d, 0d);
        Result r = Optimizer2D.optimize(new Input(List.of(sheet(1000, 1000, 1)), List.of(p), o), System.nanoTime() + SECOND);
        PlacedPart placed = r.sheets().get(0).parts().get(0);
        assertThat(Math.max(placed.length(), placed.width())).isEqualTo(498);
        assertThat(Math.min(placed.length(), placed.width())).isEqualTo(398);
        assertThat(r.summary().edgeBanding()).isEqualTo(2 * 500 + 2 * 400);
    }

    @Test
    void usable_offcuts_are_marked() {
        Input in = new Input(List.of(sheet(2000, 1000, 1)), List.of(part("A", 1000, 1000, 1, false)),
                new Options(0d, 0d, true, "AUTO", false, 0d, false, 300d, 200d));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND);
        assertThat(r.sheets().get(0).offcuts()).anySatisfy(o -> {
            assertThat(o.usable()).isTrue();
            assertThat(o.length() * o.width()).isEqualTo(1000 * 1000);
        });
    }

    @Test
    void identical_full_sheets_stay_one_layout() {
        Input in = new Input(List.of(sheet(2800, 2070, 20)), List.of(part("A", 1300, 900, 12, false)), options(4, 10, true, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + SECOND);
        assertValid(in, r);
        assertThat(r.sheets()).hasSize(1);
        assertThat(r.sheets().get(0).count()).isEqualTo(3);
    }

    @Test
    void result_is_deterministic() {
        Input in = new Input(List.of(sheet(2800, 2070, 20)),
                List.of(part("A", 713, 451, 9, false), part("B", 377, 290, 17, false), part("C", 1201, 333, 5, true)),
                options(4, 10, true, "AUTO"));
        Result a = Optimizer2D.optimize(in, System.nanoTime() + SECOND / 4);
        Result b = Optimizer2D.optimize(in, System.nanoTime() + SECOND / 4);
        assertThat(a.summary().sheets()).isEqualTo(b.summary().sheets());
    }

    @Test
    void quality_on_typical_kitchen_list() {
        // typowa lista na szafki: oczekujemy wykorzystania > 75% (bez ostatniej, niepełnej płyty liczonej osobno)
        List<Part> parts = List.of(part("Bok", 720, 560, 16, true), part("Wieniec", 564, 560, 16, false),
                part("Półka", 562, 520, 10, false), part("Front", 716, 596, 8, true), part("Listwa", 564, 100, 8, false));
        Input in = new Input(List.of(sheet(2800, 2070, 50)), parts, options(4, 10, true, "AUTO"));
        Result r = Optimizer2D.optimize(in, System.nanoTime() + 2 * SECOND);
        assertValid(in, r);
        double partsArea = parts.stream().mapToDouble(p -> p.length() * p.width() * p.quantity()).sum();
        double lowerBoundSheets = Math.ceil(partsArea / ((2800 - 20) * (2070 - 20)));
        assertThat(r.summary().sheets()).isLessThanOrEqualTo((int) lowerBoundSheets + 1);
        assertThat(r.summary().utilization()).isGreaterThan(0.75);
    }

    @Test
    void invalid_input_is_rejected() {
        assertThatThrownBy(() -> Optimizer2D.optimize(new Input(List.of(), List.of(part("A", 1, 1, 1, false)), null), 0))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> Optimizer2D.optimize(new Input(List.of(sheet(100, 100, 1)), List.of(part("A", -5, 1, 1, false)), null), 0))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> Optimizer2D.optimize(new Input(List.of(sheet(100, 100, 1)), List.of(part("A", 10, 10, 6000, false)), null), 0))
                .isInstanceOf(InvalidInputException.class);
    }

    // ------------------------------------------------------------ dekompozycja

    @Test
    void pinwheel_layout_is_not_guillotine() {
        // klasyczny "wiatraczek" 3×3 z 4 prostokątami 2×1 wokół środka — żadne cięcie przez całość nie istnieje
        List<Packers.Placed> pinwheel = List.of(
                placed(0, 0, 2, 1), placed(2, 0, 1, 2), placed(1, 2, 2, 1), placed(0, 1, 1, 2));
        assertThat(GuillotineDecomposition.of(pinwheel, 3, 3, true)).isNull();
        List<Packers.Placed> strips = List.of(placed(0, 0, 3, 1), placed(0, 1, 3, 1), placed(0, 2, 1, 1));
        assertThat(GuillotineDecomposition.of(strips, 3, 3, true)).isNotNull();
    }

    // ------------------------------------------------------------ walidator

    static void assertValid(Input in, Result r) {
        double kerf = in.options().kerf();
        double trim = in.options().trim();
        int[] produced = new int[in.parts().size()];
        for (SheetLayout s : r.sheets()) {
            List<PlacedPart> ps = s.parts();
            for (PlacedPart p : ps) {
                assertThat(p.x()).isGreaterThanOrEqualTo(trim - 1e-6);
                assertThat(p.y()).isGreaterThanOrEqualTo(trim - 1e-6);
                assertThat(p.x() + p.length()).isLessThanOrEqualTo(s.length() - trim + 1e-6);
                assertThat(p.y() + p.width()).isLessThanOrEqualTo(s.width() - trim + 1e-6);
                Part src = in.parts().get(p.partIndex());
                if (Boolean.TRUE.equals(src.grain())) {
                    assertThat(p.rotated()).as("słój blokuje obrót").isFalse();
                }
                produced[p.partIndex()] += s.count();
            }
            for (int i = 0; i < ps.size(); i++) {
                for (int j = i + 1; j < ps.size(); j++) {
                    PlacedPart a = ps.get(i);
                    PlacedPart b = ps.get(j);
                    boolean separated = a.x() + a.length() + kerf <= b.x() + 1e-6 || b.x() + b.length() + kerf <= a.x() + 1e-6
                            || a.y() + a.width() + kerf <= b.y() + 1e-6 || b.y() + b.width() + kerf <= a.y() + 1e-6;
                    assertThat(separated).as("formatki %s i %s rozdzielone rzazem", a, b).isTrue();
                }
            }
        }
        for (var u : r.unplaced()) {
            produced[u.partIndex()] += u.count();
        }
        for (int i = 0; i < in.parts().size(); i++) {
            assertThat(produced[i]).as("liczność pozycji %d", i).isEqualTo(in.parts().get(i).quantity());
        }
    }

    private static Packers.Placed placed(int x, int y, int w, int h) {
        return new Packers.Placed(new Packers.Item(0, 0, w, h, false), x, y, w, h, false);
    }

    static Sheet sheet(double l, double w, int qty) {
        return new Sheet("Płyta", l, w, null, null, qty, 0d);
    }

    static Part part(String name, double l, double w, int qty, boolean grain) {
        return new Part(name, l, w, null, null, qty, grain, false, false, false, false);
    }

    static Options options(double kerf, double trim, boolean guillotine, String firstCut) {
        return new Options(kerf, trim, guillotine, firstCut, false, 0d, false, 0d, 0d);
    }
}
