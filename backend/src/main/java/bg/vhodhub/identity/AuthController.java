package bg.vhodhub.identity;

import bg.vhodhub.identity.AuthService.TokenPair;
import bg.vhodhub.security.EndpointScopes.PublicEndpoint;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
@PublicEndpoint
class AuthController {
    record RegisterRequest(@NotBlank @Email String email, @NotBlank @Size(min = 8, max = 128) String password,
                           @NotBlank @Size(max = 120) String fullName, @Size(max = 32) String phone) {}
    record LoginRequest(@NotBlank String email, @NotBlank String password) {}
    record RefreshRequest(@NotBlank String refreshToken) {}

    private final AuthService auth;
    AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/register") TokenPair register(@Valid @RequestBody RegisterRequest r) { return auth.register(r.email(), r.password(), r.fullName(), r.phone()); }
    @PostMapping("/login")    TokenPair login(@Valid @RequestBody LoginRequest r)       { return auth.login(r.email(), r.password()); }
    @PostMapping("/refresh")  TokenPair refresh(@Valid @RequestBody RefreshRequest r)   { return auth.refresh(r.refreshToken()); }
}
