package pl.printo3d.onedcutter.cutter1d.controllers.cutter;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import pl.printo3d.onedcutter.cutter1d.dto.OffcutDTO;
import pl.printo3d.onedcutter.cutter1d.services.OffcutService;

@RestController
@RequestMapping("/user/offcuts")
@Validated
public class OffcutController {

    private final OffcutService service;

    public OffcutController(OffcutService service) {
        this.service = service;
    }

    @GetMapping
    public List<OffcutDTO> list(@RequestParam(defaultValue = "1D") String kind) {
        return service.list("2D".equals(kind) ? "2D" : "1D");
    }

    /** Dodaje jedną lub wiele resztek (np. wszystkie użyteczne z wyniku). */
    @PostMapping
    public List<OffcutDTO> add(@RequestBody @Size(max = 500) List<@Valid OffcutDTO> items) {
        return service.add(items);
    }

    @PutMapping("{id}")
    public OffcutDTO update(@PathVariable Long id, @Valid @RequestBody OffcutDTO dto) {
        return service.update(id, dto);
    }

    @DeleteMapping("{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("consume")
    public ResponseEntity<Void> consume(@RequestBody @Size(max = 500) List<OffcutService.Consumption> used) {
        service.consume(used);
        return ResponseEntity.noContent().build();
    }
}
