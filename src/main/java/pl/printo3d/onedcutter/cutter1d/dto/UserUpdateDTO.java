package pl.printo3d.onedcutter.cutter1d.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Pola null = bez zmian. Pusty string czyści pole (telefon, strona). */
@Getter
@Setter
public class UserUpdateDTO {
    @Email(message = "Nieprawidłowy adres e-mail.")
    @Size(max = 120)
    private String email;
    @Size(max = 40, message = "Telefon: maks. 40 znaków.")
    private String phone;
    @Size(max = 200, message = "Strona: maks. 200 znaków.")
    private String website;
    private Integer activeProjectId;
    @DecimalMin(value = "0", message = "Rzaz nie może być ujemny.")
    @DecimalMax(value = "50", message = "Rzaz: maks. 50.")
    private Double defaultKerf;
    @DecimalMin(value = "0", message = "Obrzeże nie może być ujemne.")
    @DecimalMax(value = "100", message = "Obrzeże: maks. 100.")
    private Double defaultTrim;
    @Size(max = 8)
    private String currency;
}
