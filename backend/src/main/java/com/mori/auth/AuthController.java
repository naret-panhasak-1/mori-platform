package com.mori.auth;

import com.mori.auth.AuthDtos.AdminLoginRequest;
import com.mori.auth.AuthDtos.LogoutRequest;
import com.mori.auth.AuthDtos.MessageResponse;
import com.mori.auth.AuthDtos.RefreshRequest;
import com.mori.auth.AuthDtos.RequestOtpRequest;
import com.mori.auth.AuthDtos.TokenResponse;
import com.mori.auth.AuthDtos.VerifyOtpRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/otp/request")
    public MessageResponse requestOtp(@Valid @RequestBody RequestOtpRequest request) {
        authService.requestOtp(request.phone());
        return new MessageResponse("Verification code sent");
    }

    @PostMapping("/otp/verify")
    public TokenResponse verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        return authService.verifyOtp(request);
    }

    @PostMapping("/admin/login")
    public TokenResponse adminLogin(@Valid @RequestBody AdminLoginRequest request) {
        return authService.adminLogin(request);
    }

    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    public MessageResponse logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request.refreshToken());
        return new MessageResponse("Logged out");
    }
}
