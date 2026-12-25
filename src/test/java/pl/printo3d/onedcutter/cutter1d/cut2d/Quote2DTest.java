package pl.printo3d.onedcutter.cutter1d.cut2d;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.printo3d.onedcutter.cutter1d.cut2d.Quote2D.Material;
import pl.printo3d.onedcutter.cutter1d.cut2d.Quote2D.MaterialQuote;
import pl.printo3d.onedcutter.cutter1d.cut2d.Quote2D.QuotePart;
import pl.printo3d.onedcutter.cutter1d.cut2d.Quote2D.Quote;
import pl.printo3d.onedcutter.cutter1d.cut2d.Quote2D.Rates;
import pl.printo3d.onedcutter.cutter1d.cut2d.Quote2D.Request;

class Quote2DTest {

    private static final Rates RATES = new Rates(2d, 10d, 1d, 5d, 4d, 20d, 30d);

    private static Material board(String key, boolean half) {
        return new Material(key, "Płyta " + key, 2800d, 2070d, 200d, half, null, null);
    }

    private static QuotePart part(String material, double l, double w, int n) {
        return new QuotePart("f", material, l, w, n, true, null, null, 0d, 0d);
    }

    private static MaterialQuote only(boolean half, QuotePart... parts) {
        return Quote2D.quote(new Request(List.of(board("a", half)), List.of(parts), 4d, 10d, RATES), 800).materials().get(0);
    }

    private static int placed(MaterialQuote q) {
        return q.sheets().stream().mapToInt(s -> s.count() * s.parts().size()).sum();
    }

    @Test
    void a_few_parts_need_only_half_a_sheet() {
        MaterialQuote q = only(true, part("a", 700, 500, 4));
        assertThat(q.fullSheets()).isZero();
        assertThat(q.halfSheets()).isEqualTo(1);
        assertThat(q.paidSheets()).isEqualTo(0.5);
        assertThat(q.costs().boards()).isEqualTo(100);
        assertThat(placed(q)).isEqualTo(4);
    }

    @Test
    void without_halves_the_whole_sheet_is_paid() {
        MaterialQuote q = only(false, part("a", 700, 500, 4));
        assertThat(q.fullSheets()).isEqualTo(1);
        assertThat(q.costs().boards()).isEqualTo(200);
    }

    @Test
    void long_parts_go_on_the_half_cut_lengthwise() {
        MaterialQuote q = only(true, part("a", 2700, 400, 2));
        assertThat(q.halfSheets()).isEqualTo(1);
        assertThat(q.sheets().get(0).length()).isEqualTo(2800);
        assertThat(q.sheets().get(0).width()).isEqualTo(1035);
    }

    @Test
    void last_sheet_becomes_a_half_and_nothing_is_lost() {
        // 2700 x 1000: dwie na arkusz, więc trzy to półtora arkusza
        MaterialQuote q = only(true, part("a", 2700, 1000, 3));
        assertThat(q.fullSheets()).isEqualTo(1);
        assertThat(q.halfSheets()).isEqualTo(1);
        assertThat(placed(q)).isEqualTo(3);
        assertThat(q.costs().boards()).isEqualTo(300);
    }

    @Test
    void identical_sheets_give_up_only_one_of_them() {
        MaterialQuote q = only(true, part("a", 1300, 1900, 4), part("a", 1300, 900, 1));
        assertThat(q.fullSheets()).isEqualTo(2);
        assertThat(q.halfSheets()).isEqualTo(1);
        assertThat(placed(q)).isEqualTo(5);
    }

    @Test
    void full_sheets_stay_when_a_half_is_too_small() {
        MaterialQuote q = only(true, part("a", 2700, 2000, 2));
        assertThat(q.fullSheets()).isEqualTo(2);
        assertThat(q.halfSheets()).isZero();
    }

    private static QuotePart loose(double l, double w, int n) {
        return new QuotePart("f", "a", l, w, n, false, null, null, 0d, 0d);
    }

    @Test
    void leftover_stays_in_one_piece_when_everything_fits() {
        // HDF z szafki pod TV: na połówkę nie wejdzie, ale trzy dna mają stanąć jedno pod drugim, a nie obok długiej formatki
        MaterialQuote q = only(true, loose(1098, 1498, 1), loose(1548, 448, 1), loose(400, 466, 2), loose(468, 400, 1));
        assertThat(q.paidSheets()).isEqualTo(1);
        assertThat(placed(q)).isEqualTo(5);
        assertThat(q.sheets().get(0).parts()).allSatisfy(p -> assertThat(p.x() + p.length()).isLessThanOrEqualTo(1558));
        assertThat(q.sheets().get(0).offcuts()).anySatisfy(o -> {
            assertThat(o.length()).isEqualTo(1228);
            assertThat(o.width()).isEqualTo(2050);
        });
    }

    @Test
    void tight_sets_that_fit_on_a_half_are_found() {
        // połówka pocięta losowo na 12 formatek z 8% luzu: ułożenie na połówce na pewno istnieje
        int found = 0;
        for (int seed = 0; seed < 40; seed++) {
            java.util.Random r = new java.util.Random(seed * 1000L + 12);
            boolean across = r.nextBoolean();
            double k = Math.sqrt(0.92);
            List<QuotePart> parts = new java.util.ArrayList<>();
            divide(r, (across ? 1384 : 2784) * k, (across ? 2054 : 1019) * k, 12, parts);
            Quote quote = Quote2D.quote(new Request(List.of(board("a", true)), parts, 4d, 10d, RATES), 20_000);
            if (quote.materials().get(0).paidSheets() == 0.5) {
                found++;
            }
        }
        assertThat(found).isGreaterThanOrEqualTo(36);   // przed poprawką 25
    }

    private static void divide(java.util.Random r, double w, double h, int n, List<QuotePart> out) {
        if (n == 1) {
            out.add(loose(Math.floor(w - 4), Math.floor(h - 4), 1));
            return;
        }
        boolean vertical = r.nextDouble() < w / (w + h);
        double f = 0.25 + 0.5 * r.nextDouble();
        int first = Math.max(1, Math.min(n - 1, (int) Math.round(n * f)));
        divide(r, vertical ? w * f : w, vertical ? h : h * f, first, out);
        divide(r, vertical ? w * (1 - f) : w, vertical ? h : h * (1 - f), n - first, out);
    }

    @Test
    void services_are_counted_per_piece() {
        QuotePart p = new QuotePart("bok", "a", 1000d, 500d, 2, true, List.of(true, false, false, false),
                List.of(List.of(0d, 0d), List.of(1000d, 0d), List.of(1000d, 200d), List.of(600d, 500d), List.of(0d, 500d)), 1000d, 900d);
        MaterialQuote q = only(true, p);
        assertThat(q.costs().banding()).isEqualTo(10);          // 2 x 1 m x 5
        assertThat(q.costs().grooves()).isEqualTo(7.2);         // 2 x 0,9 m x 4
        assertThat(q.shapes()).isEqualTo(2);
        assertThat(q.shapeMeters()).isEqualTo(1.0);             // skos 400 x 300 = 500 mm, dwie sztuki
        assertThat(q.costs().shapes()).isEqualTo(70);           // 2 x 20 + 1 m x 30
        assertThat(q.costs().total()).isCloseTo(q.costs().boards() + q.costs().cutting() + 10 + 7.2 + 70, org.assertj.core.data.Offset.offset(0.001));
    }

    @Test
    void materials_are_not_mixed_and_indexes_point_at_the_request() {
        Quote q = Quote2D.quote(new Request(List.of(board("a", true), board("b", true)),
                List.of(part("a", 500, 500, 1), part("b", 600, 400, 2), part("a", 300, 300, 1)), 4d, 10d, RATES), 800);
        assertThat(q.materials()).hasSize(2);
        assertThat(q.materials().get(0).sheets().get(0).parts()).extracting("partIndex").containsExactlyInAnyOrder(0, 2);
        assertThat(q.materials().get(1).sheets().get(0).parts()).extracting("partIndex").containsOnly(1);
        assertThat(q.costs().boards()).isEqualTo(200);
    }

    @Test
    void part_larger_than_the_sheet_is_reported_and_not_charged() {
        MaterialQuote q = only(true, part("a", 3000, 500, 1), part("a", 500, 500, 1));
        assertThat(q.unplaced()).hasSize(1);
        assertThat(q.unplaced().get(0).partIndex()).isZero();
        assertThat(q.pieces()).isEqualTo(1);
        assertThat(q.halfSheets()).isEqualTo(1);
    }

    @Test
    void the_same_question_gets_the_same_answer() {
        List<QuotePart> many = new java.util.ArrayList<>();
        for (int i = 0; i < 60; i++) {
            many.add(part("a", 300 + 37 * (i % 13), 200 + 53 * (i % 7), 2));
        }
        Request r = new Request(List.of(board("a", true)), many, 4d, 10d, RATES);
        assertThat(Quote2D.quote(r, 20_000)).isEqualTo(Quote2D.quote(r, 20_000));
    }

    @Test
    void nonsense_is_rejected() {
        assertThatThrownBy(() -> Quote2D.quote(new Request(List.of(board("a", true)), List.of(part("x", 1, 1, 1)), 4d, 10d, RATES), 100))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> Quote2D.quote(new Request(List.of(board("a", true)), List.of(part("a", 100, 100, 1)), 4d, 10d,
                new Rates(-1d, null, null, null, null, null, null)), 100)).isInstanceOf(InvalidInputException.class);
    }
}
