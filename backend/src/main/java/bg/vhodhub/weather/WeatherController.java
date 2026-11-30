package bg.vhodhub.weather;

import bg.vhodhub.security.ActiveContext;
import bg.vhodhub.security.RequiresRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

import static bg.vhodhub.security.Role.*;

@RestController
@RequestMapping("/api/v1/weather")
class WeatherController {
    record LocationRequest(@NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
                           @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {}

    private final WeatherForecastService forecasts;
    private final WeatherForecastUpdater updater;

    WeatherController(WeatherForecastService forecasts, WeatherForecastUpdater updater) {
        this.forecasts = forecasts;
        this.updater = updater;
    }

    @GetMapping("/forecast")
    @RequiresRole({MANAGER, OWNER, TENANT})
    WeatherForecastService.Forecast forecast(ActiveContext ctx) {
        return forecasts.forecast(ctx);
    }

    @PutMapping("/location")
    @RequiresRole(MANAGER)
    WeatherForecastService.Location setLocation(ActiveContext ctx, @Valid @RequestBody LocationRequest request) {
        return forecasts.setLocation(ctx, request.latitude(), request.longitude());
    }

    @PostMapping("/refresh")
    @RequiresRole(MANAGER)
    WeatherForecastService.Forecast refresh(ActiveContext ctx) {
        return updater.refresh(ctx);
    }
}
