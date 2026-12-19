package pl.printo3d.onedcutter.cutter1d.dto;

import java.util.List;

public record SheetProjectListDTO(Long activeProjectId, List<SheetProjectDTO> projects) {
}
