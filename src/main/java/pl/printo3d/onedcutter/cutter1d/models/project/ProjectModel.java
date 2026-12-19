package pl.printo3d.onedcutter.cutter1d.models.project;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import lombok.Getter;
import lombok.Setter;

/**
 * Projekt rozkroju: lista surowca, lista odcinków, opcje i ostatni wynik (JSON).
 */
@Entity
@Getter
@Setter
public class ProjectModel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String projectName;
    private LocalDateTime projectCreated;
    private LocalDateTime projectModified;

    @Column(columnDefinition = "TEXT")
    private String projectResults;

    /** Historia obliczeń (JSON z frontendu: migawki wejścia + wynik), ostatnie kilka. */
    @Column(columnDefinition = "TEXT")
    private String resultHistory;

    /** Tryb warsztatowy: odhaczone elementy (JSON z frontendu). */
    @Column(columnDefinition = "TEXT")
    private String workshopProgress;

    /** Token linku tylko do odczytu; null = nieudostępniony. */
    @Column(unique = true, length = 64)
    private String shareToken;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "project_id", referencedColumnName = "id")
    private List<CutUnit> cutList = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "project_id", referencedColumnName = "id")
    private List<StockUnit> stockList = new ArrayList<>();

    @OneToOne(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "cut_options_id", referencedColumnName = "id", unique = true)
    private CutOptions cutOptions;

    /** Kolumnę user_id ustawia relacja UserModel.savedProjectModels; tu tylko do odczytu (zapytania po właścicielu). */
    @Column(name = "user_id", insertable = false, updatable = false)
    private Long userId;

    @PrePersist
    public void prepersist() {
        LocalDateTime now = LocalDateTime.now();
        if (projectCreated == null) {
            projectCreated = now;
        }
        if (projectModified == null) {
            projectModified = now;
        }
    }

    public ProjectModel() {
    }

    public static ProjectModel createDefault(String name) {
        ProjectModel p = new ProjectModel();
        p.setProjectName(name);
        p.getCutList().add(new CutUnit("220", "5"));
        p.getCutList().add(new CutUnit("260", "5"));
        p.getStockList().add(new StockUnit("0", "1000", "6", "0"));
        p.getStockList().add(new StockUnit("1", "1000", "5", "0"));
        p.setCutOptions(new CutOptions(false, 0d, false, false, 1000));
        return p;
    }

    /**
     * Przepisuje edytowalne dane z projektu przysłanego przez klienta. Kopiujemy WARTOŚCI do nowych
     * encji / istniejących opcji, zamiast podpinać obiekty z requestu: te miały id z klienta, więc
     * Hibernate scalał je z dowolnym istniejącym wierszem o tym id (także cudzym).
     */
    public void applyChanges(ProjectModel incoming) {
        if (incoming.getProjectName() != null) {
            this.projectName = incoming.getProjectName();
        }
        if (incoming.getCutList() != null) {
            this.cutList.clear();
            incoming.getCutList().forEach(c -> {
                CutUnit u = new CutUnit(c.getCutLength(), c.getCutPcs(), c.getName());
                u.setAngleLeft(c.getAngleLeft());
                u.setAngleRight(c.getAngleRight());
                this.cutList.add(u);
            });
        }
        if (incoming.getStockList() != null) {
            this.stockList.clear();
            incoming.getStockList().forEach(s -> this.stockList.add(
                    new StockUnit(s.getIdFront(), s.getStockLength(), s.getStockPcs(), s.getStockPrice(), s.getName())));
        }
        if (incoming.getCutOptions() != null) {
            if (this.cutOptions == null) {
                this.cutOptions = new CutOptions();
            }
            this.cutOptions.copyFrom(incoming.getCutOptions());
        }
        this.projectResults = incoming.getProjectResults();
        // null = klient nie wysłał (starsza wersja) — nie kasujemy
        if (incoming.getResultHistory() != null) {
            this.resultHistory = incoming.getResultHistory();
        }
        if (incoming.getWorkshopProgress() != null) {
            this.workshopProgress = incoming.getWorkshopProgress();
        }
        this.projectModified = LocalDateTime.now();
    }
}
