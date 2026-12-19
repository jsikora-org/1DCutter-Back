package pl.printo3d.onedcutter.cutter1d.services;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.printo3d.onedcutter.cutter1d.exceptions.project.NoProjectStorageSpaceException;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectDoesntExistException;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectRemovalException;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.user.UserModel;
import pl.printo3d.onedcutter.cutter1d.repo.ProjectRepository;
import pl.printo3d.onedcutter.cutter1d.repo.UserRepo;

@Service
@Transactional
public class ProjectService {

    public static final int MAX_PROJECTS = 5;

    private final CurrentUserService currentUser;
    private final ProjectRepository projectRepository;
    private final UserRepo userRepo;

    public ProjectService(CurrentUserService currentUser, ProjectRepository projectRepository, UserRepo userRepo) {
        this.currentUser = currentUser;
        this.projectRepository = projectRepository;
        this.userRepo = userRepo;
    }

    @Transactional(readOnly = true)
    public List<ProjectModel> getAllUserProjects() {
        return currentUser.get().getSavedProjectModels();
    }

    @Transactional(readOnly = true)
    public ProjectModel getProject(Long projectId) {
        return owned(currentUser.get(), projectId);
    }

    public ProjectModel addNewProject() {
        return addNewProject(null);
    }

    /** Nowy projekt (domyślny albo kopia/szablon z source) staje się aktywnym. */
    public ProjectModel addNewProject(ProjectModel source) {
        UserModel user = currentUser.get();
        if (user.getSavedProjectModels().size() >= MAX_PROJECTS) {
            throw new NoProjectStorageSpaceException("Możesz mieć maksymalnie " + MAX_PROJECTS + " projektów.");
        }
        // Najpierw sam projekt (persist nadaje id temu obiektowi); save() na zarządzanym userze robi
        // merge, który utrwaliłby KOPIĘ projektu i zostawił nam obiekt bez id.
        ProjectModel created = ProjectModel.createDefault("Nowy projekt");
        if (source != null) {
            created.applyChanges(source);
        } else if (user.getDefaultKerf() != null) {
            created.getCutOptions().setOptionSzrank(user.getDefaultKerf());
        }
        ProjectModel project = projectRepository.save(created);
        user.getSavedProjectModels().add(project);
        user.refreshProjectCount();
        user.activate(project);
        userRepo.save(user);
        return project;
    }

    public ProjectModel editProject(Long projectId, ProjectModel incoming) {
        if ((incoming.getResultHistory() != null && incoming.getResultHistory().length() > 2_000_000)
                || (incoming.getWorkshopProgress() != null && incoming.getWorkshopProgress().length() > 500_000)) {
            throw new pl.printo3d.onedcutter.cutter1d.cut2d.InvalidInputException("Historia/postęp projektu są za duże.");
        }
        ProjectModel project = owned(currentUser.get(), projectId);
        project.applyChanges(incoming);
        return projectRepository.save(project);
    }

    public void removeProject(Long projectId) {
        UserModel user = currentUser.get();
        ProjectModel project = owned(user, projectId);
        if (user.getSavedProjectModels().size() <= 1) {
            throw new ProjectRemovalException("Nie można usunąć ostatniego projektu.");
        }
        boolean wasActive = project == user.getActiveProject();
        user.getSavedProjectModels().remove(project);
        user.refreshProjectCount();
        if (wasActive || user.getActiveProjectModel() == project) {
            user.activate(user.getSavedProjectModels().get(user.getSavedProjectModels().size() - 1));
        }
        // Najpierw odpinamy (FK active_project_model, user_id), potem kasujemy wiersz projektu.
        userRepo.save(user);
        projectRepository.delete(project);
    }

    public String share(Long projectId) {
        ProjectModel project = owned(currentUser.get(), projectId);
        if (project.getShareToken() == null) {
            project.setShareToken(ShareTokens.newToken());
            projectRepository.save(project);
        }
        return project.getShareToken();
    }

    public void unshare(Long projectId) {
        ProjectModel project = owned(currentUser.get(), projectId);
        project.setShareToken(null);
        projectRepository.save(project);
    }

    private ProjectModel owned(UserModel user, Long projectId) {
        return user.getSavedProjectModels().stream()
                .filter(p -> p.getId() != null && p.getId().equals(projectId))
                .findFirst()
                .orElseThrow(() -> new ProjectDoesntExistException("Nie znaleziono projektu."));
    }
}
