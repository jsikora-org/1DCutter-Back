package pl.printo3d.onedcutter.cutter1d.services;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.printo3d.onedcutter.cutter1d.dto.PasswordChangeDTO;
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
import pl.printo3d.onedcutter.cutter1d.repo.SheetProjectRepository;
import pl.printo3d.onedcutter.cutter1d.repo.UserRepo;
import pl.printo3d.onedcutter.cutter1d.utility.JWTUtil;

@Service
@Transactional
public class UserService {

    private final UserRepo userRepo;
    private final JWTUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUser;
    private final SheetProjectRepository sheetProjectRepository;
    private final pl.printo3d.onedcutter.cutter1d.repo.OffcutRepository offcutRepository;

    public UserService(UserRepo userRepo, JWTUtil jwtUtil, PasswordEncoder passwordEncoder, CurrentUserService currentUser,
            SheetProjectRepository sheetProjectRepository, pl.printo3d.onedcutter.cutter1d.repo.OffcutRepository offcutRepository) {
        this.sheetProjectRepository = sheetProjectRepository;
        this.offcutRepository = offcutRepository;
        this.userRepo = userRepo;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.currentUser = currentUser;
    }

    public AuthResponse doLogin(AuthRequest request) {
        UserModel user = userRepo.findByUsername(request.getUsername());
        // Jeden komunikat dla złego loginu i hasła — nie zdradzamy, które konta istnieją.
        if (user == null || request.getPassword() == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Nieprawidłowy login lub hasło.");
        }
        if (passwordEncoder.upgradeEncoding(user.getPassword())) {
            user.setPassword(passwordEncoder.encode(request.getPassword())); // podbicie kosztu bcrypt
            userRepo.save(user);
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
        if (dto.getEmail() != null) {
            String email = dto.getEmail().trim();
            if (email.isEmpty()) {
                user.setEmail(null);
            } else if (!email.equalsIgnoreCase(user.getEmail() == null ? "" : user.getEmail())) {
                if (userRepo.existsByEmail(email)) {
                    throw new UserExistsException("Konto z tym adresem e-mail już istnieje.");
                }
                user.setEmail(email);
            }
        }
        if (dto.getPhone() != null) {
            user.setPhone(blankToNull(dto.getPhone()));
        }
        if (dto.getWebsite() != null) {
            user.setWebsite(blankToNull(dto.getWebsite()));
        }
        if (dto.getDefaultKerf() != null) {
            user.setDefaultKerf(dto.getDefaultKerf());
        }
        if (dto.getDefaultTrim() != null) {
            user.setDefaultTrim(dto.getDefaultTrim());
        }
        if (dto.getCurrency() != null) {
            user.setCurrency(blankToNull(dto.getCurrency()));
        }
        if (dto.getUnit() != null) {
            user.setUnit(dto.getUnit());
        }
        if (dto.getCompanyName() != null) {
            user.setCompanyName(blankToNull(dto.getCompanyName()));
        }
        if (dto.getCompanyDetails() != null) {
            user.setCompanyDetails(blankToNull(dto.getCompanyDetails()));
        }
        if (dto.getQuoteSettings() != null) {
            user.setQuoteSettings(blankToNull(dto.getQuoteSettings()));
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

    /** Logo do wyceny jako data URL (PNG/JPEG/SVG/WebP), maks. ~400 kB; null/pusty = usuń. */
    public void setLogo(String dataUrl) {
        UserModel user = currentUser.get();
        if (dataUrl == null || dataUrl.isBlank()) {
            user.setCompanyLogo(null);
        } else {
            if (!dataUrl.matches("^data:image/(png|jpeg|svg\\+xml|webp);base64,[A-Za-z0-9+/=]+$")) {
                throw new pl.printo3d.onedcutter.cutter1d.cut2d.InvalidInputException("Logo musi być obrazem PNG, JPEG, SVG lub WebP.");
            }
            if (dataUrl.length() > 550_000) {
                throw new pl.printo3d.onedcutter.cutter1d.cut2d.InvalidInputException("Logo jest za duże (maks. 400 kB).");
            }
            user.setCompanyLogo(dataUrl);
        }
        userRepo.save(user);
    }

    @Transactional(readOnly = true)
    public String getLogo() {
        return currentUser.get().getCompanyLogo();
    }

    public void changePassword(PasswordChangeDTO dto) {
        UserModel user = currentUser.get();
        if (!passwordEncoder.matches(dto.getCurrentPassword(), user.getPassword())) {
            throw new BadCredentialsException("Obecne hasło jest nieprawidłowe.");
        }
        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        userRepo.save(user);
    }

    /** Usuwa konto zalogowanego użytkownika (wymaga hasła) razem z projektami 1D i 2D. */
    public void removeCurrentUser(String password) {
        UserModel user = currentUser.get();
        if (password == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new BadCredentialsException("Nieprawidłowe hasło.");
        }
        sheetProjectRepository.deleteByUserId(user.getId());
        offcutRepository.deleteByUserId(user.getId());
        user.activate(null);
        userRepo.save(user);
        userRepo.delete(user);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
