package pl.printo3d.onedcutter.cutter1d.services;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import pl.printo3d.onedcutter.cutter1d.exceptions.user.UserDoesntExistsException;
import pl.printo3d.onedcutter.cutter1d.models.user.UserModel;
import pl.printo3d.onedcutter.cutter1d.repo.UserRepo;

/**
 * Zalogowany użytkownik jako encja zarządzana w bieżącej transakcji. Principal z filtra JWT jest
 * ładowany poza transakcją serwisu, więc tutaj pobieramy go ponownie po id.
 */
@Service
public class CurrentUserService {

    private final UserRepo userRepo;

    public CurrentUserService(UserRepo userRepo) {
        this.userRepo = userRepo;
    }

    public UserModel get() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserModel principal)) {
            throw new UserDoesntExistsException("Brak zalogowanego użytkownika.");
        }
        return userRepo.findById(principal.getId())
                .orElseThrow(() -> new UserDoesntExistsException("Użytkownik nie istnieje."));
    }
}
