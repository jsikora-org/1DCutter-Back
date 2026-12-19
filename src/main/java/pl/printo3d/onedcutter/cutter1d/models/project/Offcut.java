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

/** Resztka w magazynie użytkownika: pręt (1D: length) albo kawałek płyty (2D: length × width). Wymiary w mm. */
@Entity
@Table(name = "offcut", indexes = @Index(name = "ix_offcut_user", columnList = "user_id"))
@Getter
@Setter
public class Offcut {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** "1D" albo "2D". */
    @Column(nullable = false, length = 2)
    private String kind;

    private String name;
    private Double length;
    private Double width;
    private Double thickness;
    private String material;
    private Integer quantity;
    private String note;
    private String sourceProject;
    private LocalDateTime created;

    @PrePersist
    void prepersist() {
        if (created == null) {
            created = LocalDateTime.now();
        }
    }
}
