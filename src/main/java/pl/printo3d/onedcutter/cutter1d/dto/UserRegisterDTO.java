package pl.printo3d.onedcutter.cutter1d.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserRegisterDTO {
    @NotBlank(message = "Podaj nazwę użytkownika.")
    @Size(min = 3, max = 50, message = "Nazwa użytkownika: 3–50 znaków.")
    private String username;

    @NotBlank(message = "Podaj hasło.")
    @Size(min = 6, max = 100, message = "Hasło musi mieć co najmniej 6 znaków.")
    private String password;

    @NotBlank(message = "Podaj adres e-mail.")
    @Email(message = "Nieprawidłowy adres e-mail.")
    private String email;
}
