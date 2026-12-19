package pl.printo3d.onedcutter.cutter1d.dto;

import lombok.Getter;
import lombok.Setter;

/** Pola null = bez zmian. */
@Getter
@Setter
public class UserUpdateDTO {
    private String phone;
    private String website;
    private Integer activeProjectId;
}
