package pl.printo3d.onedcutter.cutter1d.models.user;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.fasterxml.jackson.annotation.JsonIgnore;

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
import pl.printo3d.onedcutter.cutter1d.dto.UserRegisterDTO;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;

@Entity
@Getter
@Setter
public class UserModel implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false, updatable = false)
    private Long id;

    private String uuid;
    private String username;
    @JsonIgnore
    private String password;
    private String role;
    private String email;
    private String phone;
    private String website;
    private Integer numberOfSavedItems;
    private Integer activeProjectId;

    /** Aktywny projekt 2D (SheetProject). */
    private Long activeSheetProjectId;

    /** Ustawienia domyślne dla nowych projektów. */
    private Double defaultKerf;
    private Double defaultTrim;
    private String currency;
    /** Jednostka wyświetlania: mm, cm, m, in (dane zawsze w mm). */
    private String unit;

    /** Wycena: dane firmy, logo (data URL) i domyślne stawki (JSON z frontendu). */
    private String companyName;
    @Column(columnDefinition = "TEXT")
    private String companyDetails;
    @Column(columnDefinition = "TEXT")
    @JsonIgnore
    private String companyLogo;
    @Column(columnDefinition = "TEXT")
    private String quoteSettings;

    /**
     * Ten sam projekt co jeden z {@link #savedProjectModels} — trzymany obok activeProjectId dla zgodności
     * ze schematem bazy. Ustawiane WYŁĄCZNIE przez {@link #activate(ProjectModel)}, żeby oba pola nie
     * rozjeżdżały się (wcześniej addNewProject zmieniał jedno bez drugiego).
     */
    @OneToOne
    @JoinColumn(name = "active_project_model", referencedColumnName = "id")
    @Setter(lombok.AccessLevel.NONE)
    private ProjectModel activeProjectModel;

    @OneToMany(cascade = { CascadeType.ALL })
    @JoinColumn(name = "user_id", referencedColumnName = "id")
    private List<ProjectModel> savedProjectModels = new ArrayList<>();

    @PrePersist
    public void prepersist() {
        if (uuid == null) {
            uuid = UUID.randomUUID().toString();
        }
        if (role == null) {
            role = "VIP";
        }
    }

    public UserModel() {
    }

    public UserModel(UserRegisterDTO dto) {
        this.username = dto.getUsername();
        this.password = dto.getPassword();
        this.email = dto.getEmail();
    }

    public UserModel(String username, String password, String email) {
        this.username = username;
        this.password = password;
        this.email = email;
    }

    /** Aktywny projekt wg activeProjectId (porównanie wartości, nie referencji Long). */
    public ProjectModel getActiveProject() {
        if (activeProjectId != null) {
            for (ProjectModel p : savedProjectModels) {
                if (p.getId() != null && p.getId().longValue() == activeProjectId.longValue()) {
                    return p;
                }
            }
        }
        return savedProjectModels.isEmpty() ? null : savedProjectModels.get(0);
    }

    public void activate(ProjectModel project) {
        this.activeProjectModel = project;
        this.activeProjectId = project == null ? null : Math.toIntExact(project.getId());
    }

    public void refreshProjectCount() {
        this.numberOfSavedItems = savedProjectModels.size();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Collections.singleton(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
