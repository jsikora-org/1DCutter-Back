package pl.printo3d.onedcutter.cutter1d.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PasswordConfirmDTO {
    @NotBlank(message = "Podaj hasło.")
    private String password;
}
