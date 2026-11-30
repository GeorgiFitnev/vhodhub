package bg.vhodhub.snow;

import bg.vhodhub.security.ActiveContext;
import bg.vhodhub.security.RequiresRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static bg.vhodhub.security.Role.*;

@RestController
@RequestMapping("/api/v1/snow-cleaning")
@RequiresRole(MANAGER)
class SnowCleaningController {
    record CreateSeasonRequest(@NotNull LocalDate startDate, @NotNull LocalDate endDate) {}
    record SwapRequest(@NotNull LocalDate firstDate, @NotNull LocalDate secondDate) {}
    record SettingsRequest(@NotNull Boolean enabled) {}

    private final SnowCleaningService service;

    SnowCleaningController(SnowCleaningService service) {
        this.service = service;
    }

    @GetMapping("/settings")
    @RequiresRole({MANAGER, OWNER, TENANT})
    SnowCleaningService.Settings settings(ActiveContext ctx) {
        return service.settings(ctx);
    }

    @PutMapping("/settings")
    SnowCleaningService.Settings setEnabled(ActiveContext ctx, @Valid @RequestBody SettingsRequest request) {
        return service.setEnabled(ctx, request.enabled());
    }

    @PostMapping("/seasons")
    @ResponseStatus(HttpStatus.CREATED)
    SnowCleaningService.SeasonSchedule create(ActiveContext ctx, @Valid @RequestBody CreateSeasonRequest request) {
        return service.createSeason(ctx, request.startDate(), request.endDate());
    }

    @GetMapping("/seasons")
    @RequiresRole({MANAGER, OWNER, TENANT})
    List<SnowCleaningService.SeasonSummary> seasons(ActiveContext ctx) {
        return service.seasons(ctx);
    }

    @GetMapping("/seasons/{seasonId}/assignments")
    @RequiresRole({MANAGER, OWNER, TENANT})
    List<SnowCleaningService.AssignmentView> assignments(ActiveContext ctx, @PathVariable UUID seasonId) {
        return service.assignments(ctx, seasonId);
    }

    @PostMapping("/seasons/{seasonId}/swap")
    List<SnowCleaningService.AssignmentView> swap(ActiveContext ctx, @PathVariable UUID seasonId,
                                                   @Valid @RequestBody SwapRequest request) {
        return service.swap(ctx, seasonId, request.firstDate(), request.secondDate());
    }

    @PostMapping("/seasons/{seasonId}/assignments/{date}/skip")
    List<SnowCleaningService.AssignmentView> skip(ActiveContext ctx, @PathVariable UUID seasonId,
                                                   @PathVariable LocalDate date) {
        return service.skip(ctx, seasonId, date);
    }

    @PostMapping("/seasons/{seasonId}/assignments/{date}/reinstate")
    List<SnowCleaningService.AssignmentView> reinstate(ActiveContext ctx, @PathVariable UUID seasonId,
                                                       @PathVariable LocalDate date) {
        return service.reinstate(ctx, seasonId, date);
    }
}
