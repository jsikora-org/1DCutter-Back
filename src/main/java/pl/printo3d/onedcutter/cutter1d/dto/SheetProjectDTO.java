package pl.printo3d.onedcutter.cutter1d.dto;

import java.time.LocalDateTime;
import java.util.List;

import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D;

/** Projekt 2D w API: dane rozpakowane z JSON-a, wynik jako string (jak projectResults w 1D). */
public record SheetProjectDTO(Long id, String projectName, LocalDateTime projectCreated, LocalDateTime projectModified,
        List<Model2D.Sheet> sheets, List<Model2D.Part> parts, Model2D.Options options, String projectResults,
        String resultHistory, String workshopProgress, String shareToken) {
}
