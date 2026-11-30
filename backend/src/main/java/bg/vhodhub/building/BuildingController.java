package bg.vhodhub.building;

import bg.vhodhub.building.BuildingService.*;
import bg.vhodhub.identity.ContextDto;
import bg.vhodhub.security.*;
import bg.vhodhub.security.EndpointScopes.NoContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

import static bg.vhodhub.security.Role.*;

@RestController
class BuildingController {
    record BuildingRequest(@NotBlank @Size(max = 160) String name, @NotBlank @Size(max = 240) String addressLine,
                           @NotBlank @Size(max = 80) String city, @Size(max = 12) String postalCode, @Size(max = 8) String entrance,
                           @Pattern(regexp = "^[A-Za-z]{2}[0-9]{2}[A-Za-z0-9 ]{11,40}$", message = "invalid IBAN") String iban,
                           @Size(max = 80) String bankName, @Min(1) @Max(28) Integer feeDueDay) {
        BuildingData data() { return new BuildingData(name, addressLine, city, postalCode, entrance, iban, bankName, feeDueDay); }
    }

    private final BuildingService service;
    BuildingController(BuildingService service) { this.service = service; }

    @PostMapping("/api/v1/me/buildings") @NoContext @ResponseStatus(HttpStatus.CREATED)
    ContextDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody BuildingRequest r) {
        return service.createForUser(UUID.fromString(jwt.getSubject()), r.data());
    }

    @GetMapping("/api/v1/buildings/current") @RequiresRole({MANAGER, OWNER, TENANT, PORTER})
    BuildingView current(ActiveContext ctx) { return service.current(ctx); }

    @PutMapping("/api/v1/buildings/current") @RequiresRole(MANAGER)
    BuildingView update(ActiveContext ctx, @Valid @RequestBody BuildingRequest r) { return service.update(ctx, r.data()); }
}
