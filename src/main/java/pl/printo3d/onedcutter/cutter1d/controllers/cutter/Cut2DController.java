package pl.printo3d.onedcutter.cutter1d.controllers.cutter;

import java.util.concurrent.TimeUnit;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import pl.printo3d.onedcutter.cutter1d.cut2d.InvalidInputException;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D;
import pl.printo3d.onedcutter.cutter1d.cut2d.Optimizer2D;

@RestController
public class Cut2DController {

    /** Niezalogowani: limity jak w UI (1 rodzaj płyty, 10 pozycji formatek) i krótszy czas. */
    public static final int FREE_SHEET_TYPES = 1;
    public static final int FREE_PART_ROWS = 10;

    @PostMapping("/cut2d")
    public Model2D.Result cut(@RequestBody Model2D.Input input) {
        return Optimizer2D.optimize(input, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(3000));
    }

    @PostMapping("/cut2dfree")
    public Model2D.Result cutFree(@RequestBody Model2D.Input input) {
        if (input.sheets() != null && input.sheets().size() > FREE_SHEET_TYPES) {
            throw new InvalidInputException("Bez konta: maks. " + FREE_SHEET_TYPES + " rodzaj płyty.");
        }
        if (input.parts() != null && input.parts().size() > FREE_PART_ROWS) {
            throw new InvalidInputException("Bez konta: maks. " + FREE_PART_ROWS + " pozycji formatek.");
        }
        return Optimizer2D.optimize(input, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1500));
    }
}
