package pl.printo3d.onedcutter.cutter1d.controllers.cutter;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pl.printo3d.onedcutter.cutter1d.dto.SheetProjectDTO;
import pl.printo3d.onedcutter.cutter1d.dto.SheetProjectListDTO;
import pl.printo3d.onedcutter.cutter1d.services.SheetProjectService;

@RestController
@RequestMapping("/user/sheet-projects")
public class SheetProjectController {

    private final SheetProjectService service;

    public SheetProjectController(SheetProjectService service) {
        this.service = service;
    }

    @GetMapping
    public SheetProjectListDTO list() {
        return service.list();
    }

    /** Body opcjonalne: kopia istniejącego projektu albo szablon. */
    @PostMapping
    public SheetProjectDTO create(@RequestBody(required = false) SheetProjectDTO source) {
        return service.create(source);
    }

    @PatchMapping("{id}")
    public SheetProjectDTO update(@PathVariable Long id, @RequestBody SheetProjectDTO dto) {
        return service.update(id, dto);
    }

    @PutMapping("active")
    public SheetProjectListDTO activate(@RequestBody Map<String, Long> body) {
        return service.activate(body.get("id"));
    }

    @PostMapping("{id}/share")
    public Map<String, String> share(@PathVariable Long id) {
        return Map.of("token", service.share(id));
    }

    @DeleteMapping("{id}/share")
    public ResponseEntity<Void> unshare(@PathVariable Long id) {
        service.unshare(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
