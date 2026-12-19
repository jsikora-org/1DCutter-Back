package pl.printo3d.onedcutter.cutter1d.services;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import pl.printo3d.onedcutter.cutter1d.algorithms.Algorithm;
import pl.printo3d.onedcutter.cutter1d.algorithms.BestFitDecreasing;
import pl.printo3d.onedcutter.cutter1d.algorithms.CuttingProblem;
import pl.printo3d.onedcutter.cutter1d.algorithms.MinPatternsSolver;
import pl.printo3d.onedcutter.cutter1d.algorithms.MinWasteSolver;
import pl.printo3d.onedcutter.cutter1d.algorithms.Solution;
import pl.printo3d.onedcutter.cutter1d.models.WorkPiece;
import pl.printo3d.onedcutter.cutter1d.models.project.CutOptions;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.results.CutterProduct;
import pl.printo3d.onedcutter.cutter1d.models.results.ResultModel;

/**
 * Liczenie rozkroju — bez zapisu (projekt z wynikiem zapisuje frontend przez PATCH /user/project/{id}).
 * Wybór metody: CutOptions.algorithm (patrz {@link Algorithm}). Metody oznaczone loggedOnly dla
 * niezalogowanych spadają do First Fit.
 */
@Service
public class CutService {

    /** Limit czasu dla metod optymalizacyjnych; po nim zwracają najlepsze znalezione rozwiązanie. */
    private static final long TIME_LIMIT_SECONDS = 8;

    private final ResultService resultService;
    private final ResolveService resolveService;

    public CutService(ResultService resultService, ResolveService resolveService) {
        this.resultService = resultService;
        this.resolveService = resolveService;
    }

    public ResultModel calculateProject(ProjectModel projectModel) {
        return calculate(projectModel, true);
    }

    public ResultModel calculateProjectFree(ProjectModel projectModel) {
        return calculate(projectModel, false);
    }

    public ResultModel calculate(ProjectModel project, boolean loggedIn) {
        normalize(project);
        CutOptions options = project.getCutOptions();
        Algorithm algorithm = Algorithm.parse(options.getAlgorithm(), options.isOptionAlgo());
        if (algorithm.loggedOnly && !loggedIn) {
            algorithm = Algorithm.FIRST_FIT;
        }

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIME_LIMIT_SECONDS);
        CuttingProblem problem = CuttingProblem.from(project);
        Solution solution = null;
        CutterProduct product = switch (algorithm) {
            case FIRST_FIT -> resolveService.firstFit(project);
            case LEGACY -> resolveService.newAlgo(resolveService.firstFit(project), project);
            case BEST_FIT -> toProduct(problem, solution = BestFitDecreasing.solve(problem));
            case MIN_WASTE -> toProduct(problem, solution = MinWasteSolver.solve(problem, deadline));
            case MIN_PATTERNS -> toProduct(problem, solution = MinPatternsSolver.solve(problem,
                    options.getOptionWasteTolerance() == null ? 0.05 : options.getOptionWasteTolerance() / 100.0, deadline));
        };

        ResultModel result = resultService.makeFullResults(product, project);
        result.setAlgorithm(algorithm.name());
        result.setPatternCount(product.getWorkPiecesList().size());
        if (solution != null && solution.lowerBound != null) {
            result.setLowerBound(solution.lowerBound);
            result.setLowerBoundKind(problem.byPrice ? "cost" : "material");
            result.setProvenOptimal(solution.provenOptimal);
        }
        return result;
    }

    /** Rozwiązanie z nowych algorytmów -> struktura, z której ResultService buduje wynik dla frontu. */
    private static CutterProduct toProduct(CuttingProblem p, Solution s) {
        CutterProduct product = new CutterProduct();
        List<WorkPiece> pieces = new ArrayList<>();
        for (Solution.Placed placed : s.placed) {
            int stock = placed.pattern().stock();
            WorkPiece wp = new WorkPiece(p.stockId[stock], p.stockLength[stock], placed.times());
            int[] counts = placed.pattern().counts();
            for (int i = 0; i < counts.length; i++) { // odcinki malejąco
                for (int k = 0; k < counts[i]; k++) {
                    wp.cut(p.itemLength[i]);
                }
            }
            pieces.add(wp);
        }
        // najczęściej powtarzane rozkroje na górze
        pieces.sort((a, b) -> Integer.compare(b.getPatternCount(), a.getPatternCount()));
        product.setWorkPiecesList(pieces);
        List<Double> notFitted = new ArrayList<>();
        for (int i = 0; i < s.unfitted.length; i++) {
            for (int k = 0; k < s.unfitted[i]; k++) {
                notFitted.add(p.itemLength[i]);
            }
        }
        product.setNotFittedPieces(notFitted);
        return product;
    }

    /**
     * Algorytmy wiążą pręty z wierszem surowca przez idFront (np. przy liczeniu kosztu). Numerujemy wiersze
     * sami, zamiast ufać klientowi. Puste ceny = 0, brak opcji = domyślne.
     */
    private static void normalize(ProjectModel project) {
        var stock = project.getStockList();
        for (int i = 0; i < stock.size(); i++) {
            stock.get(i).setIdFront(String.valueOf(i));
            if (stock.get(i).getStockPrice() == null || stock.get(i).getStockPrice().isBlank()) {
                stock.get(i).setStockPrice("0");
            }
        }
        if (project.getCutOptions() == null) {
            project.setCutOptions(new CutOptions(false, 0d, false, false, 1000));
        }
        CutOptions o = project.getCutOptions();
        if (o.getOptionSzrank() == null) {
            o.setOptionSzrank(0d);
        }
        if (o.getOptionIterations() == null) {
            o.setOptionIterations(1000);
        }
    }
}
