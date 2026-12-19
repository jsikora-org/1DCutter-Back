package pl.printo3d.onedcutter.cutter1d.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import pl.printo3d.onedcutter.cutter1d.models.project.CutOptions;
import pl.printo3d.onedcutter.cutter1d.models.project.CutUnit;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.project.StockUnit;
import pl.printo3d.onedcutter.cutter1d.models.results.CutterProduct;
import pl.printo3d.onedcutter.cutter1d.models.results.ResultModel;

class ResultServiceTest {

    private final ResolveService resolveService = new ResolveService();
    private final ResultService resultService = new ResultService();


    @Test
    void makeFullResults_should_return_return_results(){
        ProjectModel projectModel = setupProject();
        CutterProduct testCutterProduct = resolveService.firstFit(projectModel);

        ResultModel actualResults = resultService.makeFullResults(testCutterProduct, projectModel);

        assertEquals(actualResults.getResultBars().size(), resultService.makeFullResults(testCutterProduct, projectModel).getResultBars().size());
    }

    @Test
    void makeFullResults_should_return_notFittedBars(){
        ProjectModel testProjectModel = setup_NotFittedToStockProject();
        CutterProduct testCutterProduct = resolveService.firstFit(testProjectModel);

        ResultModel actualResults = resultService.makeFullResults(testCutterProduct, testProjectModel);

        assertNotNull( actualResults.getRemainBars() );
    }



    ProjectModel setupProject() {
        ProjectModel projectModel = new ProjectModel();

        projectModel.setCutList(new ArrayList<>(Arrays.asList(
                new CutUnit("200", "2"),
                new CutUnit("300", "2"))));
        projectModel.setStockList(new ArrayList<>(Arrays.asList(
                new StockUnit("0", "1000", "1", "0"),
                new StockUnit("1", "1000", "2", "0"))));
        projectModel.setCutOptions(
                new CutOptions(false, 0d, false, false, 1000));
        projectModel.setProjectName("Test project");
        projectModel.setProjectCreated(LocalDateTime.now());
        projectModel.setProjectModified(LocalDateTime.now());

        return projectModel;
    }

    ProjectModel setup_NotFittedToStockProject() {
        ProjectModel projectModel = new ProjectModel();

        projectModel.setCutList(new ArrayList<>(Arrays.asList(
                new CutUnit("200", "5"),
                new CutUnit("300", "5"))));
        projectModel.setStockList(new ArrayList<>(Arrays.asList(
                new StockUnit("0", "1000", "1", "10"),
                new StockUnit("1", "1000", "1", "20"))));
        projectModel.setCutOptions(
                new CutOptions(false, 4d, false, false, 1000));
        projectModel.setProjectName("Test project");
        projectModel.setProjectCreated(LocalDateTime.now());
        projectModel.setProjectModified(LocalDateTime.now());

        return projectModel;
    }
}