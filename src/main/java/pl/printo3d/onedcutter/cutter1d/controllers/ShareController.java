package pl.printo3d.onedcutter.cutter1d.controllers;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.repo.ProjectRepository;
import pl.printo3d.onedcutter.cutter1d.services.SheetProjectService;

/**
 * Publiczny podgląd udostępnionego projektu (tylko do odczytu). Zwraca dane wejściowe i ostatni wynik, bez
 * historii, postępu i danych właściciela.
 */
@RestController
public class ShareController {

    private final ProjectRepository projects;
    private final SheetProjectService sheetProjects;

    public ShareController(ProjectRepository projects, SheetProjectService sheetProjects) {
        this.projects = projects;
        this.sheetProjects = sheetProjects;
    }

    @GetMapping("/share/{token}")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> get(@PathVariable String token) {
        if (token == null || token.length() < 20 || token.length() > 64) {
            return ResponseEntity.notFound().build();
        }
        var oneD = projects.findByShareToken(token);
        if (oneD.isPresent()) {
            ProjectModel p = oneD.get();
            Map<String, Object> project = new java.util.LinkedHashMap<>();
            project.put("projectName", p.getProjectName());
            project.put("projectModified", p.getProjectModified());
            project.put("cutList", p.getCutList());
            project.put("stockList", p.getStockList());
            project.put("cutOptions", p.getCutOptions());
            project.put("projectResults", p.getProjectResults());
            return ResponseEntity.ok(Map.of("mode", "1D", "project", project));
        }
        return sheetProjects.byShareToken(token)
                .<ResponseEntity<Map<String, Object>>>map(p -> ResponseEntity.ok(Map.of("mode", "2D", "project", p)))
                .orElse(ResponseEntity.notFound().build());
    }
}
