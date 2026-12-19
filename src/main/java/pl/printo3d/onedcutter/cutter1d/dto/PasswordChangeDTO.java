package pl.printo3d.onedcutter.cutter1d.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PasswordChangeDTO {
    @NotBlank(message = "Podaj obecne hasło.")
    private String currentPassword;

    @NotBlank(message = "Podaj nowe hasło.")
    @Size(min = 6, max = 100, message = "Nowe hasło musi mieć co najmniej 6 znaków.")
    private String newPassword;
}
