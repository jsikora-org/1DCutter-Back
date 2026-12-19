package pl.printo3d.onedcutter.cutter1d.controllers.user;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import pl.printo3d.onedcutter.cutter1d.dto.PasswordChangeDTO;
import pl.printo3d.onedcutter.cutter1d.dto.PasswordConfirmDTO;
import pl.printo3d.onedcutter.cutter1d.dto.UserDTO;
import pl.printo3d.onedcutter.cutter1d.dto.UserUpdateDTO;
import pl.printo3d.onedcutter.cutter1d.services.UserService;

@RequestMapping("/user")
@RestController
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<UserDTO> getUser() {
        return ResponseEntity.status(HttpStatus.OK).body(userService.getUser());
    }

    @PatchMapping
    public ResponseEntity<UserDTO> updateUser(@Valid @RequestBody UserUpdateDTO userUpdateDTO) {
        return ResponseEntity.status(HttpStatus.OK).body(userService.updateUser(userUpdateDTO));
    }

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody PasswordChangeDTO dto) {
        userService.changePassword(dto);
        return ResponseEntity.noContent().build();
    }

    /** Usunięcie własnego konta — wymaga hasła. */
    @PostMapping("/delete")
    public ResponseEntity<Void> removeUser(@Valid @RequestBody PasswordConfirmDTO dto) {
        userService.removeCurrentUser(dto.getPassword());
        return ResponseEntity.noContent().build();
    }
}
