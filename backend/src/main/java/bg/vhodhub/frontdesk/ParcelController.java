package bg.vhodhub.frontdesk;

import bg.vhodhub.frontdesk.ParcelService.*;
import bg.vhodhub.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import static bg.vhodhub.security.Role.*;

@RestController
@RequestMapping("/api/v1/frontdesk/parcels")
@RequiresRole(PORTER)
class ParcelController {
    record LogRequest(@NotNull UUID apartmentId, @Size(max = 80) String carrier, @Size(max = 80) String trackingRef, @Size(max = 300) String description) {}
    record CollectRequest(@NotBlank @Size(max = 120) String collectedByName) {}

    private final ParcelService service;
    ParcelController(ParcelService service) { this.service = service; }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    ParcelView log(ActiveContext ctx, @Valid @RequestBody LogRequest r) {
        return service.log(ctx, new LogParcel(r.apartmentId(), r.carrier(), r.trackingRef(), r.description()));
    }

    @PostMapping("/{id}/collect")
    ParcelView collect(ActiveContext ctx, @PathVariable UUID id, @Valid @RequestBody CollectRequest r) { return service.collect(ctx, id, r.collectedByName()); }

    /** Staff: pending list for the building. Residents: their own apartment's recent parcels. */
    @GetMapping @RequiresRole({PORTER, MANAGER, OWNER, TENANT})
    List<ParcelView> list(ActiveContext ctx, @RequestParam(required = false) String status) { return service.list(ctx, status); }
}
