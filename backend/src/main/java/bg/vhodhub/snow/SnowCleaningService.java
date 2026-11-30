package bg.vhodhub.snow;

import bg.vhodhub.common.AuditLog;
import bg.vhodhub.common.BusinessException;
import bg.vhodhub.security.ActiveContext;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SnowCleaningService {
    private static final long MAX_SEASON_DAYS = 366;

    public record SeasonSummary(UUID id, LocalDate startDate, LocalDate endDate) {}
    public record SeasonSchedule(UUID id, LocalDate startDate, LocalDate endDate, List<AssignmentView> assignments) {}
    public record Settings(boolean enabled) {}
    public record AssignmentView(UUID id, LocalDate date, UUID apartmentId, String apartmentNumber,
                                 UUID scheduledApartmentId, String scheduledApartmentNumber, String status) {}

    private final JdbcTemplate jdbc;
    private final AuditLog audit;

    public SnowCleaningService(JdbcTemplate jdbc, AuditLog audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    @Transactional
    public SeasonSchedule createSeason(ActiveContext ctx, LocalDate startDate, LocalDate endDate) {
        requireEnabled(ctx);
        if (endDate.isBefore(startDate)) {
            throw BusinessException.unprocessable("INVALID_DATE_RANGE", "endDate must not be before startDate");
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) + 1 > MAX_SEASON_DAYS) {
            throw BusinessException.unprocessable("SEASON_TOO_LONG", "A snow-cleaning season cannot exceed 366 days");
        }

        lockBuilding(ctx.buildingId());
        boolean overlaps = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM snow_cleaning_seasons
                    WHERE building_id = ? AND start_date <= ? AND end_date >= ?
                )""", Boolean.class, ctx.buildingId(), endDate, startDate));
        if (overlaps) {
            throw BusinessException.conflict("SEASON_OVERLAP", "The date range overlaps an existing snow-cleaning season");
        }

        List<SnowCleaningRotation.Participant> participants = jdbc.query("""
                SELECT id, number FROM apartments WHERE building_id = ? ORDER BY number
                """, (rs, row) -> new SnowCleaningRotation.Participant(
                rs.getObject("id", UUID.class), rs.getString("number")), ctx.buildingId());
        if (participants.isEmpty()) {
            throw BusinessException.conflict("NO_APARTMENTS", "Add apartments before creating a snow-cleaning season");
        }

        UUID seasonId = jdbc.queryForObject("""
                INSERT INTO snow_cleaning_seasons (building_id, start_date, end_date, created_by_user_id)
                VALUES (?, ?, ?, ?) RETURNING id
                """, UUID.class, ctx.buildingId(), startDate, endDate, ctx.userId());
        List<SnowCleaningRotation.PlannedAssignment> plan =
                SnowCleaningRotation.plan(startDate, endDate, participants);
        for (SnowCleaningRotation.PlannedAssignment assignment : plan) {
            jdbc.update("""
                    INSERT INTO snow_cleaning_assignments
                        (season_id, building_id, assignment_date, apartment_id, scheduled_apartment_id)
                    VALUES (?, ?, ?, ?, ?)
                    """, seasonId, ctx.buildingId(), assignment.date(), assignment.apartmentId(), assignment.apartmentId());
        }
        audit.record(ctx, "SNOW_CLEANING_SEASON_CREATED", "snow_cleaning_season", seasonId,
                Map.of("startDate", startDate, "endDate", endDate, "assignments", plan.size()));
        return new SeasonSchedule(seasonId, startDate, endDate, queryAssignments(ctx, seasonId));
    }

    public List<SeasonSummary> seasons(ActiveContext ctx) {
        requireEnabled(ctx);
        return jdbc.query("""
                SELECT id, start_date, end_date FROM snow_cleaning_seasons
                WHERE building_id = ? ORDER BY start_date DESC
                """, (rs, row) -> new SeasonSummary(rs.getObject("id", UUID.class),
                rs.getObject("start_date", LocalDate.class), rs.getObject("end_date", LocalDate.class)),
                ctx.buildingId());
    }

    public List<AssignmentView> assignments(ActiveContext ctx, UUID seasonId) {
        requireEnabled(ctx);
        requireSeason(ctx, seasonId, false);
        return queryAssignments(ctx, seasonId);
    }

    @Transactional
    public List<AssignmentView> swap(ActiveContext ctx, UUID seasonId, LocalDate firstDate, LocalDate secondDate) {
        requireEnabled(ctx);
        if (firstDate.equals(secondDate)) {
            throw BusinessException.unprocessable("SAME_ASSIGNMENT_DATE", "Choose two different dates to swap");
        }
        requireSeason(ctx, seasonId, true);
        AssignmentRow first = assignmentForUpdate(ctx, seasonId, firstDate);
        AssignmentRow second = assignmentForUpdate(ctx, seasonId, secondDate);
        if (!"SCHEDULED".equals(first.status()) || !"SCHEDULED".equals(second.status())) {
            throw BusinessException.conflict("ASSIGNMENT_SKIPPED", "Skipped assignments cannot be swapped");
        }

        jdbc.update("UPDATE snow_cleaning_assignments SET apartment_id = ? WHERE id = ?",
                second.apartmentId(), first.id());
        jdbc.update("UPDATE snow_cleaning_assignments SET apartment_id = ? WHERE id = ?",
                first.apartmentId(), second.id());
        audit.record(ctx, "SNOW_CLEANING_ASSIGNMENTS_SWAPPED", "snow_cleaning_season", seasonId,
                Map.of("firstDate", firstDate, "secondDate", secondDate));
        return queryAssignments(ctx, seasonId);
    }

    @Transactional
    public List<AssignmentView> skip(ActiveContext ctx, UUID seasonId, LocalDate date) {
        requireEnabled(ctx);
        requireSeason(ctx, seasonId, true);
        AssignmentRow assignment = assignmentForUpdate(ctx, seasonId, date);
        if (!"SKIPPED".equals(assignment.status())) {
            jdbc.update("UPDATE snow_cleaning_assignments SET status = 'SKIPPED' WHERE id = ?", assignment.id());
            audit.record(ctx, "SNOW_CLEANING_ASSIGNMENT_SKIPPED", "snow_cleaning_assignment", assignment.id(),
                    Map.of("date", date));
        }
        return queryAssignments(ctx, seasonId);
    }

    @Transactional
    public List<AssignmentView> reinstate(ActiveContext ctx, UUID seasonId, LocalDate date) {
        requireEnabled(ctx);
        requireSeason(ctx, seasonId, true);
        AssignmentRow assignment = assignmentForUpdate(ctx, seasonId, date);
        if ("SKIPPED".equals(assignment.status())) {
            jdbc.update("UPDATE snow_cleaning_assignments SET status = 'SCHEDULED' WHERE id = ?", assignment.id());
            audit.record(ctx, "SNOW_CLEANING_ASSIGNMENT_REINSTATED", "snow_cleaning_assignment", assignment.id(),
                    Map.of("date", date));
        }
        return queryAssignments(ctx, seasonId);
    }

    public Settings settings(ActiveContext ctx) {
        Boolean enabled = jdbc.queryForObject(
                "SELECT snow_cleaning_enabled FROM buildings WHERE id = ?", Boolean.class, ctx.buildingId());
        if (enabled == null) throw BusinessException.notFound("BUILDING_NOT_FOUND");
        return new Settings(enabled);
    }

    @Transactional
    public Settings setEnabled(ActiveContext ctx, boolean enabled) {
        int updated = jdbc.update("UPDATE buildings SET snow_cleaning_enabled = ?, updated_at = now() WHERE id = ?",
                enabled, ctx.buildingId());
        if (updated == 0) throw BusinessException.notFound("BUILDING_NOT_FOUND");
        audit.record(ctx, enabled ? "SNOW_CLEANING_ENABLED" : "SNOW_CLEANING_DISABLED",
                "building", ctx.buildingId(), Map.of("enabled", enabled));
        return new Settings(enabled);
    }

    private void requireEnabled(ActiveContext ctx) {
        if (!settings(ctx).enabled()) {
            throw BusinessException.conflict("SNOW_CLEANING_DISABLED", "A manager must enable snow cleaning for this building");
        }
    }

    private void lockBuilding(UUID buildingId) {
        try {
            jdbc.queryForObject("SELECT id FROM buildings WHERE id = ? FOR UPDATE", UUID.class, buildingId);
        } catch (EmptyResultDataAccessException e) {
            throw BusinessException.notFound("BUILDING_NOT_FOUND");
        }
    }

    private void requireSeason(ActiveContext ctx, UUID seasonId, boolean forUpdate) {
        String sql = "SELECT id FROM snow_cleaning_seasons WHERE id = ? AND building_id = ?"
                + (forUpdate ? " FOR UPDATE" : "");
        try {
            jdbc.queryForObject(sql, UUID.class, seasonId, ctx.buildingId());
        } catch (EmptyResultDataAccessException e) {
            throw BusinessException.notFound("SNOW_CLEANING_SEASON_NOT_FOUND");
        }
    }

    private AssignmentRow assignmentForUpdate(ActiveContext ctx, UUID seasonId, LocalDate date) {
        try {
            return jdbc.queryForObject("""
                    SELECT id, apartment_id, status FROM snow_cleaning_assignments
                    WHERE season_id = ? AND building_id = ? AND assignment_date = ? FOR UPDATE
                    """, (rs, row) -> new AssignmentRow(rs.getObject("id", UUID.class),
                    rs.getObject("apartment_id", UUID.class), rs.getString("status")),
                    seasonId, ctx.buildingId(), date);
        } catch (EmptyResultDataAccessException e) {
            throw BusinessException.notFound("SNOW_CLEANING_ASSIGNMENT_NOT_FOUND");
        }
    }

    private List<AssignmentView> queryAssignments(ActiveContext ctx, UUID seasonId) {
        return jdbc.query("""
                SELECT a.id, a.assignment_date, a.apartment_id, current.number AS apartment_number,
                       a.scheduled_apartment_id, scheduled.number AS scheduled_apartment_number, a.status
                FROM snow_cleaning_assignments a
                JOIN apartments current ON current.id = a.apartment_id AND current.building_id = a.building_id
                JOIN apartments scheduled ON scheduled.id = a.scheduled_apartment_id AND scheduled.building_id = a.building_id
                WHERE a.season_id = ? AND a.building_id = ?
                ORDER BY a.assignment_date
                """, (rs, row) -> new AssignmentView(rs.getObject("id", UUID.class),
                rs.getObject("assignment_date", LocalDate.class), rs.getObject("apartment_id", UUID.class),
                rs.getString("apartment_number"), rs.getObject("scheduled_apartment_id", UUID.class),
                rs.getString("scheduled_apartment_number"), rs.getString("status")),
                seasonId, ctx.buildingId());
    }

    private record AssignmentRow(UUID id, UUID apartmentId, String status) {}
}
