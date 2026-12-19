package pl.printo3d.onedcutter.cutter1d.services;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.printo3d.onedcutter.cutter1d.dto.UserDTO;
import pl.printo3d.onedcutter.cutter1d.dto.UserRegisterDTO;
import pl.printo3d.onedcutter.cutter1d.dto.UserUpdateDTO;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectDoesntExistException;
import pl.printo3d.onedcutter.cutter1d.exceptions.user.BadCredentialsException;
import pl.printo3d.onedcutter.cutter1d.exceptions.user.UserDoesntExistsException;
import pl.printo3d.onedcutter.cutter1d.exceptions.user.UserExistsException;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.user.AuthRequest;
import pl.printo3d.onedcutter.cutter1d.models.user.AuthResponse;
import pl.printo3d.onedcutter.cutter1d.models.user.UserModel;
import pl.printo3d.onedcutter.cutter1d.repo.UserRepo;
import pl.printo3d.onedcutter.cutter1d.utility.JWTUtil;

@Service
@Transactional
public class UserService {

    private final UserRepo userRepo;
    private final JWTUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUser;

    public UserService(UserRepo userRepo, JWTUtil jwtUtil, PasswordEncoder passwordEncoder, CurrentUserService currentUser) {
        this.userRepo = userRepo;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public AuthResponse doLogin(AuthRequest request) {
        UserModel user = userRepo.findByUsername(request.getUsername());
        // Jeden komunikat dla złego loginu i hasła — nie zdradzamy, które konta istnieją.
        if (user == null || request.getPassword() == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Nieprawidłowy login lub hasło.");
        }
        return new AuthResponse(jwtUtil.generateToken(user));
    }

    public UserDTO addUser(UserRegisterDTO dto) {
        if (userRepo.existsByUsername(dto.getUsername())) {
            throw new UserExistsException("Użytkownik o tej nazwie już istnieje.");
        }
        if (userRepo.existsByEmail(dto.getEmail())) {
            throw new UserExistsException("Konto z tym adresem e-mail już istnieje.");
        }
        UserModel user = new UserModel(dto);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.getSavedProjectModels().add(ProjectModel.createDefault("Default project"));
        user.refreshProjectCount();
        userRepo.save(user); // nadaje id projektowi
        user.activate(user.getSavedProjectModels().get(0));
        return new UserDTO(userRepo.save(user));
    }

    @Transactional(readOnly = true)
    public UserDTO getUser() {
        return new UserDTO(currentUser.get());
    }

    /** Aktualizuje tylko pola przysłane (null = bez zmian), więc zmiana aktywnego projektu nie czyści profilu. */
    public UserDTO updateUser(UserUpdateDTO dto) {
        UserModel user = currentUser.get();
        if (dto.getPhone() != null) {
            user.setPhone(dto.getPhone());
        }
        if (dto.getWebsite() != null) {
            user.setWebsite(dto.getWebsite());
        }
        if (dto.getActiveProjectId() != null) {
            long wanted = dto.getActiveProjectId();
            ProjectModel project = user.getSavedProjectModels().stream()
                    .filter(p -> p.getId() != null && p.getId() == wanted)
                    .findFirst()
                    .orElseThrow(() -> new ProjectDoesntExistException("Nie znaleziono projektu."));
            user.activate(project);
        }
        return new UserDTO(userRepo.save(user));
    }

    public void removeUser(String uuid) {
        UserModel user = currentUser.get();
        if (!user.getUuid().equals(uuid)) {
            throw new UserDoesntExistsException("Nie możesz usunąć tego użytkownika.");
        }
        user.activate(null);
        userRepo.save(user);
        userRepo.delete(user);
    }
}
