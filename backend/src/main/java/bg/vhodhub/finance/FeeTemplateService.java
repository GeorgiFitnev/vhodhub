package bg.vhodhub.finance;

import bg.vhodhub.common.*;
import bg.vhodhub.security.ActiveContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class FeeTemplateService {
    public record TemplateData(String name, FeeCategory category, SplitRule splitRule, long totalAmountMinor, LocalDate startPeriod, LocalDate endPeriod) {}
    public record TemplateView(UUID id, String name, FeeCategory category, SplitRule splitRule, long totalAmountMinor,
                               LocalDate startPeriod, LocalDate endPeriod, boolean active) {}

    private final JdbcTemplate jdbc;
    private final AuditLog audit;
    public FeeTemplateService(JdbcTemplate jdbc, AuditLog audit) { this.jdbc = jdbc; this.audit = audit; }

    /** Templates are MONTHLY recurring. One-off assessments go straight to a charge run (see ChargeService). */
    @Transactional
    public UUID create(ActiveContext ctx, TemplateData d) {
        LocalDate start = d.startPeriod().withDayOfMonth(1);
        LocalDate end = d.endPeriod() == null ? null : d.endPeriod().withDayOfMonth(1);
        if (end != null && end.isBefore(start)) throw BusinessException.unprocessable("INVALID_PERIOD", "endPeriod before startPeriod");
        UUID id = jdbc.queryForObject("""
                INSERT INTO fee_templates (building_id, name, category, kind, split_rule, total_amount_minor, start_period, end_period, created_by_user_id)
                VALUES (?,?,?,'MONTHLY',?,?,?,?,?) RETURNING id""", UUID.class,
                ctx.buildingId(), d.name().trim(), d.category().name(), d.splitRule().name(), d.totalAmountMinor(), start, end, ctx.userId());
        audit.record(ctx, "FEE_TEMPLATE_CREATED", "fee_template", id, Map.of("name", d.name()));
        return id;
    }

    public List<TemplateView> list(ActiveContext ctx) {
        return jdbc.query("""
                SELECT id, name, category, split_rule, total_amount_minor, start_period, end_period, active
                FROM fee_templates WHERE building_id = ? ORDER BY active DESC, name""",
                (rs, i) -> new TemplateView(rs.getObject(1, UUID.class), rs.getString(2), FeeCategory.valueOf(rs.getString(3)),
                        SplitRule.valueOf(rs.getString(4)), rs.getLong(5), rs.getObject(6, LocalDate.class), rs.getObject(7, LocalDate.class), rs.getBoolean(8)),
                ctx.buildingId());
    }

    @Transactional
    public void deactivate(ActiveContext ctx, UUID id) {
        int n = jdbc.update("UPDATE fee_templates SET active = false WHERE id = ? AND building_id = ?", id, ctx.buildingId());
        if (n == 0) throw BusinessException.notFound("TEMPLATE_NOT_FOUND");
        audit.record(ctx, "FEE_TEMPLATE_DEACTIVATED", "fee_template", id, Map.of());
    }
}
