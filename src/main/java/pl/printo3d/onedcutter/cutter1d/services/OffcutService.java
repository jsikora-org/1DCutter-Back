package pl.printo3d.onedcutter.cutter1d.services;

import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.printo3d.onedcutter.cutter1d.cut2d.InvalidInputException;
import pl.printo3d.onedcutter.cutter1d.dto.OffcutDTO;
import pl.printo3d.onedcutter.cutter1d.exceptions.project.ProjectDoesntExistException;
import pl.printo3d.onedcutter.cutter1d.models.project.Offcut;
import pl.printo3d.onedcutter.cutter1d.repo.OffcutRepository;

/** Magazyn resztek: dodawanie (identyczne pozycje się scalają), edycja, zużycie po cięciu. */
@Service
@Transactional
public class OffcutService {

    public static final int MAX_ITEMS = 500;

    private final OffcutRepository repo;
    private final CurrentUserService currentUser;

    public OffcutService(OffcutRepository repo, CurrentUserService currentUser) {
        this.repo = repo;
        this.currentUser = currentUser;
    }

    @Transactional(readOnly = true)
    public List<OffcutDTO> list(String kind) {
        return repo.findByUserIdAndKindOrderByLengthDesc(userId(), kind).stream().map(OffcutService::toDto).toList();
    }

    public List<OffcutDTO> add(List<OffcutDTO> items) {
        Long userId = userId();
        for (OffcutDTO dto : items) {
            if ("2D".equals(dto.kind()) && dto.width() == null) {
                throw new InvalidInputException("Resztka płyty musi mieć szerokość.");
            }
            Offcut same = repo.findByUserIdAndKindOrderByLengthDesc(userId, dto.kind()).stream()
                    .filter(o -> sameItem(o, dto)).findFirst().orElse(null);
            if (same != null) {
                same.setQuantity(Math.min(10_000, same.getQuantity() + dto.quantity()));
                repo.save(same);
                continue;
            }
            if (repo.countByUserId(userId) >= MAX_ITEMS) {
                throw new InvalidInputException("Magazyn jest pełny (maks. " + MAX_ITEMS + " pozycji).");
            }
            Offcut o = new Offcut();
            o.setUserId(userId);
            apply(o, dto);
            repo.save(o);
        }
        return list(items.isEmpty() ? "1D" : items.get(0).kind());
    }

    public OffcutDTO update(Long id, OffcutDTO dto) {
        Offcut o = owned(id);
        apply(o, dto);
        return toDto(repo.save(o));
    }

    public void delete(Long id) {
        repo.delete(owned(id));
    }

    /** Zużycie po cięciu: zmniejsza ilości, pozycje z zerem znikają. */
    public void consume(List<Consumption> used) {
        for (Consumption c : used) {
            Offcut o = owned(c.id());
            int left = o.getQuantity() - Math.max(0, c.quantity());
            if (left <= 0) {
                repo.delete(o);
            } else {
                o.setQuantity(left);
                repo.save(o);
            }
        }
    }

    public record Consumption(Long id, int quantity) {
    }

    // ------------------------------------------------------------------

    private Offcut owned(Long id) {
        return repo.findByIdAndUserId(id, userId()).orElseThrow(() -> new ProjectDoesntExistException("Nie znaleziono resztki."));
    }

    private Long userId() {
        return currentUser.get().getId();
    }

    private static boolean sameItem(Offcut o, OffcutDTO d) {
        return eq(o.getLength(), d.length()) && eq(o.getWidth(), d.width()) && eq(o.getThickness(), d.thickness())
                && Objects.equals(norm(o.getMaterial()), norm(d.material())) && Objects.equals(norm(o.getName()), norm(d.name()));
    }

    private static boolean eq(Double a, Double b) {
        return a == null ? b == null : b != null && Math.abs(a - b) < 1e-6;
    }

    private static String norm(String s) {
        return s == null || s.isBlank() ? null : s.trim().toLowerCase();
    }

    private static void apply(Offcut o, OffcutDTO d) {
        o.setKind(d.kind());
        o.setName(blank(d.name()));
        o.setLength(d.length());
        o.setWidth("2D".equals(d.kind()) ? d.width() : null);
        o.setThickness(d.thickness());
        o.setMaterial(blank(d.material()));
        o.setQuantity(d.quantity());
        o.setNote(blank(d.note()));
        o.setSourceProject(blank(d.sourceProject()));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static OffcutDTO toDto(Offcut o) {
        return new OffcutDTO(o.getId(), o.getKind(), o.getName(), o.getLength(), o.getWidth(), o.getThickness(), o.getMaterial(),
                o.getQuantity(), o.getNote(), o.getSourceProject(), o.getCreated());
    }
}
