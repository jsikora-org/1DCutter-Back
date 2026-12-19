package pl.printo3d.onedcutter.cutter1d.services;

import org.springframework.stereotype.Service;

import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.results.CutterProduct;
import pl.printo3d.onedcutter.cutter1d.models.results.ResultModel;

/**
 * Samo liczenie — bez zapisu. Projekt (razem z wynikiem) zapisuje frontend przez PATCH /user/project/{id};
 * wcześniej /cut dodatkowo nadpisywał aktywny projekt danymi z requestu, ścigając się z tym zapisem.
 */
@Service
public class CutService {

    private final ResultService resultService;
    private final ResolveService resolveService;

    public CutService(ResultService resultService, ResolveService resolveService) {
        this.resultService = resultService;
        this.resolveService = resolveService;
    }

    /** Zalogowany: dostępny też nowy algorytm (optionAlgo). */
    public ResultModel calculateProject(ProjectModel projectModel) {
        normalizeStock(projectModel);
        CutterProduct cutterProduct = resolveService.firstFit(projectModel);
        if (projectModel.getCutOptions() != null && projectModel.getCutOptions().isOptionAlgo()) {
            cutterProduct = resolveService.newAlgo(cutterProduct, projectModel);
        }
        return resultService.makeFullResults(cutterProduct, projectModel);
    }

    /** Niezalogowany: tylko first fit. */
    public ResultModel calculateProjectFree(ProjectModel projectModel) {
        normalizeStock(projectModel);
        return resultService.makeFullResults(resolveService.firstFit(projectModel), projectModel);
    }

    /**
     * Algorytm wiąże pręty z wierszem surowca przez idFront (np. przy liczeniu kosztu). Numerujemy wiersze
     * sami, zamiast ufać klientowi — brak idFront dawał NPE, a stary frontend po usunięciu wiersza
     * potrafił wysłać zdublowane id. Pusta cena = 0.
     */
    private static void normalizeStock(ProjectModel projectModel) {
        var stock = projectModel.getStockList();
        for (int i = 0; i < stock.size(); i++) {
            stock.get(i).setIdFront(String.valueOf(i));
            if (stock.get(i).getStockPrice() == null || stock.get(i).getStockPrice().isBlank()) {
                stock.get(i).setStockPrice("0");
            }
        }
    }
}
