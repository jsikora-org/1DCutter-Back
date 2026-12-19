package pl.printo3d.onedcutter.cutter1d.repo;

import org.springframework.data.repository.CrudRepository;

import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;

public interface ProjectRepository extends CrudRepository<ProjectModel, Long> {

    ProjectModel findProjectModelByIdAndUserId(Long id, Long userId);

    java.util.Optional<ProjectModel> findByShareToken(String shareToken);
}
