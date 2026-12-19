package pl.printo3d.onedcutter.cutter1d.models.project;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * Projekt rozkroju 2D. Dane (płyty, formatki, opcje) i ostatni wynik trzymane jako JSON — struktura jest
 * zagnieżdżona i zmienia się razem z frontendem, relacje nic by tu nie dały.
 */
@Entity
@Table(name = "sheet_project", indexes = @Index(name = "ix_sheet_project_user", columnList = "user_id"))
@Getter
@Setter
public class SheetProject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    private String projectName;
    private LocalDateTime projectCreated;
    private LocalDateTime projectModified;

    @Column(columnDefinition = "TEXT")
    private String data;

    @Column(columnDefinition = "TEXT")
    private String results;

    @Column(columnDefinition = "TEXT")
    private String history;

    @Column(columnDefinition = "TEXT")
    private String workshopProgress;

    @Column(unique = true, length = 64)
    private String shareToken;

    @PrePersist
    void prepersist() {
        LocalDateTime now = LocalDateTime.now();
        if (projectCreated == null) {
            projectCreated = now;
        }
        if (projectModified == null) {
            projectModified = now;
        }
    }
}
