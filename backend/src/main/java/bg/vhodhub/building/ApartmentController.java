package bg.vhodhub.building;

import bg.vhodhub.building.ApartmentService.*;
import bg.vhodhub.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static bg.vhodhub.security.Role.*;

@RestController
@RequestMapping("/api/v1/apartments")
@RequiresRole(MANAGER)
class ApartmentController {
    record ApartmentRequest(@NotBlank @Size(max = 16) String number, Integer floor, @Min(0) @Max(50) int residentCount,
                            @DecimalMin("0.0") @DecimalMax("100.0") @Digits(integer = 3, fraction = 4) BigDecimal ownershipShare) {
        ApartmentData data() { return new ApartmentData(number, floor, residentCount, ownershipShare); }
    }
    record VisibilityRequest(boolean visible) {}

    private final ApartmentService service;
    ApartmentController(ApartmentService service) { this.service = service; }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    ApartmentView create(ActiveContext ctx, @Valid @RequestBody ApartmentRequest r) { return service.create(ctx, r.data()); }

    @GetMapping
    List<ApartmentView> list(ActiveContext ctx) { return service.list(ctx); }

    @PutMapping("/{id}")
    ApartmentView update(ActiveContext ctx, @PathVariable UUID id, @Valid @RequestBody ApartmentRequest r) { return service.update(ctx, id, r.data()); }

    @GetMapping("/{id}") @RequiresRole({MANAGER, OWNER, TENANT})
    ApartmentView get(ActiveContext ctx, @PathVariable UUID id) { return service.get(ctx, id); }

    @PutMapping("/{id}/tenant-fee-visibility") @RequiresRole({MANAGER, OWNER})
    ApartmentView visibility(ActiveContext ctx, @PathVariable UUID id, @RequestBody VisibilityRequest r) {
        return service.setTenantFeeVisibility(ctx, id, r.visible());
    }
}
