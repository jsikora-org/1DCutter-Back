package pl.printo3d.onedcutter.cutter1d.services;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.printo3d.onedcutter.cutter1d.algorithms.BestFitDecreasing;
import pl.printo3d.onedcutter.cutter1d.algorithms.CuttingProblem;
import pl.printo3d.onedcutter.cutter1d.algorithms.MinPatternsSolver;
import pl.printo3d.onedcutter.cutter1d.algorithms.MinWasteSolver;
import pl.printo3d.onedcutter.cutter1d.algorithms.Solution;
import pl.printo3d.onedcutter.cutter1d.models.project.CutOptions;
import pl.printo3d.onedcutter.cutter1d.models.project.CutUnit;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.project.StockUnit;
import pl.printo3d.onedcutter.cutter1d.models.results.ResultModel;

class AlgorithmsTest {

    private static final long DEADLINE = Long.MAX_VALUE;
    private final CutService cutService = new CutService(new ResultService(), new ResolveService());

    @Test
    void all_solutions_are_feasible_and_cover_demand_exactly() {
        ProjectModel project = project(3, List.of(new StockUnit("0", "6000", "50", "10"), new StockUnit("1", "4000", "50", "6")),
                List.of(cut("1180", 17), cut("970", 23), cut("745", 31), cut("530", 12), cut("310", 40)));
        CuttingProblem p = CuttingProblem.from(project);

        for (Solution s : List.of(BestFitDecreasing.solve(p), MinWasteSolver.solve(p, DEADLINE), MinPatternsSolver.solve(p, 0.05, DEADLINE))) {
            assertFeasible(p, s);
        }
    }

    @Test
    void min_waste_is_not_worse_than_first_fit_and_proves_optimum_on_easy_case() {
        // 3x 400 + 3x 300 + 3x 300 na prętach 1000: optimum = 3 pręty (400+300+300), FFD też 3; LP = 2.7 -> ⌈⌉ = 3
        ProjectModel project = project(0, List.of(new StockUnit("0", "1000", "20", "0")), List.of(cut("400", 3), cut("300", 6)));
        ResultModel ff = calc(project, null);
        ResultModel mw = calc(project, "MIN_WASTE");

        assertThat(mw.getResultUsed()).isLessThanOrEqualTo(ff.getResultUsed());
        assertThat(mw.getProvenOptimal()).isTrue();
        assertThat(mw.getResultRemainingPieces()).isEmpty();
    }

    @Test
    void min_waste_beats_first_fit_where_greedy_fails() {
        // klasyczny przypadek, w którym FFD zużywa więcej prętów niż optimum
        ProjectModel project = project(0, List.of(new StockUnit("0", "100", "100", "0")),
                List.of(cut("51", 6), cut("27", 6), cut("26", 6), cut("23", 12)));
        CuttingProblem p = CuttingProblem.from(project);
        Solution mw = MinWasteSolver.solve(p, DEADLINE);
        assertFeasible(p, mw);
        assertThat(mw.bars()).isLessThanOrEqualTo(calcBars(project, null));
        assertThat(mw.bars()).isEqualTo(9); // 6x(51+26+23) + 3x(27+27+23+23) = 9; ⌈(306+162+156+276)/100⌉ = 9
    }

    @Test
    void min_patterns_uses_no_more_patterns_than_min_waste() {
        ProjectModel project = project(4, List.of(new StockUnit("0", "6000", "200", "0")),
                List.of(cut("1430", 37), cut("1215", 52), cut("990", 44), cut("815", 61), cut("560", 75), cut("345", 90)));
        CuttingProblem p = CuttingProblem.from(project);
        Solution mw = MinWasteSolver.solve(p, DEADLINE);
        Solution mp = MinPatternsSolver.solve(p, 0.05, DEADLINE);
        assertFeasible(p, mp);
        assertThat(mp.patternCount()).isLessThanOrEqualTo(mw.patternCount());
        assertThat(mp.material(p)).isLessThanOrEqualTo(mw.material(p) * 1.05 + 1e-6);
    }

    @Test
    void not_enough_stock_reports_unfitted_pieces() {
        ProjectModel project = project(0, List.of(new StockUnit("0", "1000", "1", "0")), List.of(cut("600", 3), cut("1500", 1)));
        for (String algo : new String[] { null, "BEST_FIT", "MIN_WASTE", "MIN_PATTERNS" }) {
            ResultModel r = calc(project, algo);
            int missing = r.getResultRemainingPieces().stream().mapToInt(b -> b.getResultBarPieces().size()).sum();
            assertThat(missing).as(String.valueOf(algo)).isEqualTo(3); // 2x600 + 1500
        }
    }

    private static void assertFeasible(CuttingProblem p, Solution s) {
        int[] produced = new int[p.items()];
        int[] usedStock = new int[p.stocks()];
        for (Solution.Placed placed : s.placed) {
            assertThat(p.fits(placed.pattern().stock(), placed.pattern().counts())).isTrue();
            usedStock[placed.pattern().stock()] += placed.times();
            for (int i = 0; i < p.items(); i++) {
                produced[i] += placed.pattern().counts()[i] * placed.times();
            }
        }
        for (int i = 0; i < p.items(); i++) {
            assertThat(produced[i] + s.unfitted[i]).isEqualTo(p.demand[i] + p.unfittable[i]);
        }
        for (int j = 0; j < p.stocks(); j++) {
            assertThat(usedStock[j]).isLessThanOrEqualTo(p.stockAvailable[j]);
        }
    }

    private ResultModel calc(ProjectModel project, String algorithm) {
        project.getCutOptions().setAlgorithm(algorithm);
        return cutService.calculate(project, true);
    }

    private int calcBars(ProjectModel project, String algorithm) {
        return calc(project, algorithm).getResultNeededStock().values().stream().mapToInt(Integer::intValue).sum();
    }

    private static CutUnit cut(String len, int pcs) {
        return new CutUnit(len, String.valueOf(pcs));
    }

    private static ProjectModel project(double kerf, List<StockUnit> stock, List<CutUnit> cuts) {
        ProjectModel p = new ProjectModel();
        p.getStockList().addAll(stock);
        p.getCutList().addAll(cuts);
        p.setCutOptions(new CutOptions(false, kerf, false, false, 200));
        return p;
    }
}
