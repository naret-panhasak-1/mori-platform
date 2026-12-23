package com.mori.user;

import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.auth.AuthDtos.SessionResponse;
import com.mori.auth.AuthDtos.UpdateProfileRequest;
import com.mori.auth.AuthDtos.UserResponse;
import com.mori.security.AuthUser;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public UserResponse me(@AuthenticationPrincipal AuthUser principal) {
        return userService.getProfile(principal.id());
    }

    @PutMapping
    public UserResponse update(@AuthenticationPrincipal AuthUser principal,
                               @Valid @RequestBody UpdateProfileRequest request) {
        return userService.updateProfile(principal.id(), request);
    }

    @DeleteMapping
    public MessageResponse delete(@AuthenticationPrincipal AuthUser principal) {
        userService.deleteAccount(principal.id());
        return new MessageResponse("Account deleted");
    }

    @GetMapping("/sessions")
    public List<SessionResponse> sessions(@AuthenticationPrincipal AuthUser principal) {
        return userService.listSessions(principal.id());
    }

    @DeleteMapping("/sessions/{sessionId}")
    public MessageResponse revokeSession(@AuthenticationPrincipal AuthUser principal,
                                         @PathVariable UUID sessionId) {
        userService.revokeSession(principal.id(), sessionId);
        return new MessageResponse("Session revoked");
    }
}
