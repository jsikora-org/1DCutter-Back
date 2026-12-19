package pl.printo3d.onedcutter.cutter1d.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

import jakarta.transaction.Transactional;
import pl.printo3d.onedcutter.cutter1d.models.project.Offcut;

public interface OffcutRepository extends CrudRepository<Offcut, Long> {

    List<Offcut> findByUserIdAndKindOrderByLengthDesc(Long userId, String kind);

    Optional<Offcut> findByIdAndUserId(Long id, Long userId);

    long countByUserId(Long userId);

    @Transactional
    void deleteByUserId(Long userId);
}
