package pl.printo3d.onedcutter.cutter1d.dto;

import java.util.ArrayList;
import java.util.List;

import lombok.Getter;
import lombok.Setter;
import pl.printo3d.onedcutter.cutter1d.models.project.ProjectModel;
import pl.printo3d.onedcutter.cutter1d.models.user.UserModel;

@Getter
@Setter
public class UserDTO {

    private String uuid;
    private String username;
    private String role;
    private String email;
    private String phone;
    private String website;
    private Integer numberOfSavedItems;
    private Integer activeProjectId;
    private Double defaultKerf;
    private Double defaultTrim;
    private String currency;
    private String unit;
    private String companyName;
    private String companyDetails;
    private String quoteSettings;
    private boolean hasLogo;

    private ProjectModel activeProjectModel;
    private List<ProjectModel> savedProjectModels = new ArrayList<>();

    public UserDTO() {
    }

    public UserDTO(UserModel user) {
        this.uuid = user.getUuid();
        this.username = user.getUsername();
        this.role = user.getRole();
        this.email = user.getEmail();
        this.phone = user.getPhone();
        this.website = user.getWebsite();
        this.defaultKerf = user.getDefaultKerf();
        this.defaultTrim = user.getDefaultTrim();
        this.currency = user.getCurrency();
        this.unit = user.getUnit();
        this.companyName = user.getCompanyName();
        this.companyDetails = user.getCompanyDetails();
        this.quoteSettings = user.getQuoteSettings();
        this.hasLogo = user.getCompanyLogo() != null;
        this.savedProjectModels = user.getSavedProjectModels();
        this.numberOfSavedItems = savedProjectModels.size();
        this.activeProjectModel = user.getActiveProject();
        this.activeProjectId = activeProjectModel == null ? null : Math.toIntExact(activeProjectModel.getId());
    }
}
