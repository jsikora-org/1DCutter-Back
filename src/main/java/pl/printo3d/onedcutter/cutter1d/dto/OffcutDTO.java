package pl.printo3d.onedcutter.cutter1d.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record OffcutDTO(
        Long id,
        @NotNull @Pattern(regexp = "1D|2D", message = "Rodzaj: 1D albo 2D.") String kind,
        @Size(max = 80) String name,
        @NotNull(message = "Podaj długość.") @DecimalMin(value = "0.1", message = "Długość > 0.") @DecimalMax("100000") Double length,
        @DecimalMin(value = "0.1", message = "Szerokość > 0.") @DecimalMax("100000") Double width,
        @DecimalMin("0") @DecimalMax("1000") Double thickness,
        @Size(max = 80) String material,
        @NotNull @Min(value = 1, message = "Ilość ≥ 1.") @Max(10000) Integer quantity,
        @Size(max = 200) String note,
        @Size(max = 120) String sourceProject,
        LocalDateTime created) {
}
