package pl.printo3d.onedcutter.cutter1d.services;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import pl.printo3d.onedcutter.cutter1d.models.project.CutOptions;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.results.ResultModel;

/** Prawdziwy algorytm (bez mocków) — wcześniejsza wersja porównywała null z null z mocków. */
class CutServiceTest {

    private final CutService cutService = new CutService(new ResultService(), new ResolveService());

    @Test
    void calculateProjectFree_returns_bars_for_all_pieces() {
        ProjectModel project = ProjectModel.createDefault("test"); // 5x220 + 5x260 na 6x1000 + 5x1000

        ResultModel result = cutService.calculateProjectFree(project);

        int pieces = result.getResultBars().stream().mapToInt(b -> b.getResultBarPieces().size() * b.getStackCount()).sum();
        assertThat(pieces).isEqualTo(10);
        assertThat(result.getResultRemainingPieces()).isEmpty();
    }

    @Test
    void calculateProject_with_new_algorithm_returns_results() {
        ProjectModel project = ProjectModel.createDefault("test");
        project.setCutOptions(new CutOptions(false, 3d, false, true, 200));

        ResultModel result = cutService.calculateProject(project);

        assertThat(result.getResultBars()).isNotEmpty();
    }
}
