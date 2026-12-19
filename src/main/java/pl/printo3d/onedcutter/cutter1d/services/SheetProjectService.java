package pl.printo3d.onedcutter.cutter1d.services;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import pl.printo3d.onedcutter.cutter1d.cut2d.InvalidInputException;
import pl.printo3d.onedcutter.cutter1d.cut2d.Model2D;
import pl.printo3d.onedcutter.cutter1d.dto.SheetProjectDTO;
import pl.printo3d.onedcutter.cutter1d.dto.SheetProjectListDTO;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.NoProjectStorageSpaceException;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectDoesntExistException;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectRemovalException;
import pl.printo3d.onedcutter.cutter1d.models.project.SheetProject;
import pl.printo3d.onedcutter.cutter1d.models.user.UserModel;
import pl.printo3d.onedcutter.cutter1d.repo.SheetProjectRepository;
import pl.printo3d.onedcutter.cutter1d.repo.UserRepo;

@Service
@Transactional
public class SheetProjectService {

    public static final int MAX_PROJECTS = 5;
    private static final int MAX_DATA_CHARS = 1_000_000;
    private static final int MAX_RESULT_CHARS = 5_000_000;

    private final SheetProjectRepository repo;
    private final UserRepo userRepo;
    private final CurrentUserService currentUser;
    private final ObjectMapper json;

    public SheetProjectService(SheetProjectRepository repo, UserRepo userRepo, CurrentUserService currentUser, ObjectMapper json) {
        this.repo = repo;
        this.userRepo = userRepo;
        this.currentUser = currentUser;
        this.json = json;
    }

    /** Lista projektów 2D i aktywny; przy pierwszym wejściu tworzy projekt domyślny. */
    public SheetProjectListDTO list() {
        UserModel user = currentUser.get();
        List<SheetProject> projects = repo.findByUserIdOrderByIdAsc(user.getId());
        if (projects.isEmpty()) {
            SheetProject p = repo.save(newProject(user, null));
            user.setActiveSheetProjectId(p.getId());
            userRepo.save(user);
            projects = List.of(p);
        }
        Long stored = user.getActiveSheetProjectId();
        Long active = stored;
        if (stored == null || projects.stream().noneMatch(p -> p.getId().equals(stored))) {
            active = projects.get(0).getId();
            user.setActiveSheetProjectId(active);
            userRepo.save(user);
        }
        return new SheetProjectListDTO(active, projects.stream().map(this::toDto).toList());
    }

    /** Nowy projekt (pusty domyślny albo kopia/szablon z body); staje się aktywny. */
    public SheetProjectDTO create(SheetProjectDTO source) {
        UserModel user = currentUser.get();
        if (repo.countByUserId(user.getId()) >= MAX_PROJECTS) {
            throw new NoProjectStorageSpaceException("Możesz mieć maksymalnie " + MAX_PROJECTS + " projektów 2D.");
        }
        SheetProject p = repo.save(newProject(user, source));
        user.setActiveSheetProjectId(p.getId());
        userRepo.save(user);
        return toDto(p);
    }

    public SheetProjectDTO update(Long id, SheetProjectDTO dto) {
        SheetProject p = owned(id);
        apply(p, dto);
        p.setProjectModified(LocalDateTime.now());
        return toDto(repo.save(p));
    }

    public SheetProjectListDTO activate(Long id) {
        UserModel user = currentUser.get();
        owned(id);
        user.setActiveSheetProjectId(id);
        userRepo.save(user);
        return list();
    }

    public void delete(Long id) {
        UserModel user = currentUser.get();
        SheetProject p = owned(id);
        List<SheetProject> all = repo.findByUserIdOrderByIdAsc(user.getId());
        if (all.size() <= 1) {
            throw new ProjectRemovalException("Nie można usunąć ostatniego projektu.");
        }
        repo.delete(p);
        if (id.equals(user.getActiveSheetProjectId())) {
            user.setActiveSheetProjectId(all.stream().map(SheetProject::getId).filter(x -> !x.equals(id)).reduce((a, b) -> b).orElse(null));
            userRepo.save(user);
        }
    }

    /** Udostępnia projekt linkiem tylko do odczytu (token tworzony raz, ponowne wywołanie zwraca ten sam). */
    public String share(Long id) {
        SheetProject p = owned(id);
        if (p.getShareToken() == null) {
            p.setShareToken(ShareTokens.newToken());
            repo.save(p);
        }
        return p.getShareToken();
    }

    public void unshare(Long id) {
        SheetProject p = owned(id);
        p.setShareToken(null);
        repo.save(p);
    }

    @Transactional(readOnly = true)
    public java.util.Optional<SheetProjectDTO> byShareToken(String token) {
        return repo.findByShareToken(token).map(this::toDto).map(d -> new SheetProjectDTO(null, d.projectName(), d.projectCreated(),
                d.projectModified(), d.sheets(), d.parts(), d.options(), d.projectResults(), null, null, null));
    }

    // ---------------------------------------------------------------- pomocnicze

    private SheetProject owned(Long id) {
        return repo.findByIdAndUserId(id, currentUser.get().getId())
                .orElseThrow(() -> new ProjectDoesntExistException("Nie znaleziono projektu."));
    }

    private SheetProject newProject(UserModel user, SheetProjectDTO source) {
        SheetProject p = new SheetProject();
        p.setUserId(user.getId());
        if (source != null) {
            apply(p, source);
            if (source.projectName() == null) {
                p.setProjectName("Nowy projekt 2D");
            }
        } else {
            apply(p, defaultProject(user));
        }
        return p;
    }

    private void apply(SheetProject p, SheetProjectDTO dto) {
        if (dto.projectName() != null) {
            p.setProjectName(dto.projectName().length() > 120 ? dto.projectName().substring(0, 120) : dto.projectName());
        }
        try {
            String data = json.writeValueAsString(new Model2D.Input(dto.sheets() == null ? List.of() : dto.sheets(),
                    dto.parts() == null ? List.of() : dto.parts(), dto.options()));
            if (data.length() > MAX_DATA_CHARS) {
                throw new InvalidInputException("Projekt jest za duży.");
            }
            p.setData(data);
        } catch (JsonProcessingException e) {
            throw new InvalidInputException("Nieprawidłowe dane projektu.");
        }
        if (dto.projectResults() != null && dto.projectResults().length() > MAX_RESULT_CHARS) {
            throw new InvalidInputException("Wynik jest za duży do zapisania.");
        }
        p.setResults(dto.projectResults());
        if (dto.resultHistory() != null) {
            if (dto.resultHistory().length() > MAX_RESULT_CHARS) {
                throw new InvalidInputException("Historia obliczeń jest za duża.");
            }
            p.setHistory(dto.resultHistory());
        }
        if (dto.workshopProgress() != null) {
            if (dto.workshopProgress().length() > MAX_DATA_CHARS) {
                throw new InvalidInputException("Postęp warsztatowy jest za duży.");
            }
            p.setWorkshopProgress(dto.workshopProgress());
        }
    }

    private SheetProjectDTO toDto(SheetProject p) {
        Model2D.Input in;
        try {
            in = p.getData() == null ? new Model2D.Input(List.of(), List.of(), null) : json.readValue(p.getData(), Model2D.Input.class);
        } catch (JsonProcessingException e) {
            in = new Model2D.Input(List.of(), List.of(), null);
        }
        return new SheetProjectDTO(p.getId(), p.getProjectName(), p.getProjectCreated(), p.getProjectModified(), in.sheets(),
                in.parts(), in.options(), p.getResults(), p.getHistory(), p.getWorkshopProgress(), p.getShareToken());
    }

    static SheetProjectDTO defaultProject(UserModel user) {
        double kerf = user.getDefaultKerf() != null ? user.getDefaultKerf() : 4;
        double trim = user.getDefaultTrim() != null ? user.getDefaultTrim() : 10;
        return new SheetProjectDTO(null, "Projekt 2D", null, null,
                List.of(new Model2D.Sheet("Płyta meblowa", 2800d, 2070d, 18d, null, 10, 0d)),
                List.of(new Model2D.Part("Bok", 720d, 560d, null, null, 2, true, true, false, false, false),
                        new Model2D.Part("Wieniec", 564d, 560d, null, null, 2, false, true, false, false, false),
                        new Model2D.Part("Półka", 562d, 520d, null, null, 2, false, true, false, false, false)),
                new Model2D.Options(kerf, trim, true, "AUTO", false, 0.8, false, 200d, 100d), null, null, null, null);
    }
}
