package bg.vhodhub.finance;

import bg.vhodhub.common.*;
import bg.vhodhub.finance.SplitCalculator.*;
import bg.vhodhub.security.ActiveContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

@Service
public class ChargeService {
    public record OneOff(String name, FeeCategory category, SplitRule splitRule, long totalAmountMinor, LocalDate dueDate) {}
    public record RunSummary(UUID runId, String name, long totalAmountMinor, int unitsCharged) {}
    public record GenerationResult(YearMonth period, List<RunSummary> created, List<String> alreadyGenerated) {}
    public record RunView(UUID id, String name, FeeCategory category, SplitRule splitRule, long totalAmountMinor, LocalDate dueDate, LocalDate period) {}

    private record TemplateRow(UUID id, String name, FeeCategory category, SplitRule rule, long total) {}

    private final JdbcTemplate jdbc;
    private final AuditLog audit;
    public ChargeService(JdbcTemplate jdbc, AuditLog audit) { this.jdbc = jdbc; this.audit = audit; }

    /**
     * Idempotent: re-running for the same month creates nothing new, because
     * UNIQUE(template_id, period) + INSERT ... ON CONFLICT DO NOTHING decides atomically (safe under concurrent calls).
     */
    @Transactional
    public GenerationResult generateMonthly(ActiveContext ctx, YearMonth period) {
        LocalDate first = period.atDay(1);
        Integer dueDay = jdbc.queryForObject("SELECT fee_due_day FROM buildings WHERE id = ?", Integer.class, ctx.buildingId());
        LocalDate due = period.atDay(Math.min(dueDay, period.lengthOfMonth()));

        List<TemplateRow> templates = jdbc.query("""
                SELECT id, name, category, split_rule, total_amount_minor FROM fee_templates
                WHERE building_id = ? AND active AND kind = 'MONTHLY' AND start_period <= ? AND (end_period IS NULL OR end_period >= ?)
                ORDER BY name""",
                (rs, i) -> new TemplateRow(rs.getObject(1, UUID.class), rs.getString(2), FeeCategory.valueOf(rs.getString(3)),
                        SplitRule.valueOf(rs.getString(4)), rs.getLong(5)),
                ctx.buildingId(), first, first);
        if (templates.isEmpty()) throw BusinessException.unprocessable("NO_ACTIVE_TEMPLATES", "No active monthly fee template covers " + period);

        List<Unit> units = loadUnits(ctx.buildingId());
        List<RunSummary> created = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        for (TemplateRow t : templates) {
            String runName = t.name() + " " + period;
            UUID runId = jdbc.query("""
                    INSERT INTO charge_runs (building_id, template_id, period, name, category, split_rule, total_amount_minor, due_date, created_by_user_id)
                    VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (template_id, period) DO NOTHING RETURNING id""",
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null,
                    ctx.buildingId(), t.id(), first, runName, t.category().name(), t.rule().name(), t.total(), due, ctx.userId());
            if (runId == null) { skipped.add(runName); continue; }
            int n = insertCharges(ctx.buildingId(), runId, runName, t.category(), t.rule(), t.total(), due, first, units);
            created.add(new RunSummary(runId, runName, t.total(), n));
            audit.record(ctx, "CHARGE_RUN_CREATED", "charge_run", runId, Map.of("name", runName, "total", t.total(), "rule", t.rule().name()));
        }
        return new GenerationResult(period, created, skipped);
    }

    @Transactional
    public RunSummary createOneOff(ActiveContext ctx, OneOff r) {
        List<Unit> units = loadUnits(ctx.buildingId());
        UUID runId = jdbc.queryForObject("""
                INSERT INTO charge_runs (building_id, template_id, period, name, category, split_rule, total_amount_minor, due_date, created_by_user_id)
                VALUES (?,NULL,NULL,?,?,?,?,?,?) RETURNING id""", UUID.class,
                ctx.buildingId(), r.name().trim(), r.category().name(), r.splitRule().name(), r.totalAmountMinor(), r.dueDate(), ctx.userId());
        int n = insertCharges(ctx.buildingId(), runId, r.name().trim(), r.category(), r.splitRule(), r.totalAmountMinor(), r.dueDate(), null, units);
        audit.record(ctx, "CHARGE_RUN_CREATED", "charge_run", runId, Map.of("name", r.name(), "total", r.totalAmountMinor(), "rule", r.splitRule().name()));
        return new RunSummary(runId, r.name().trim(), r.totalAmountMinor(), n);
    }

    public List<RunView> recentRuns(ActiveContext ctx) {
        return jdbc.query("""
                SELECT id, name, category, split_rule, total_amount_minor, due_date, period
                FROM charge_runs WHERE building_id = ? ORDER BY created_at DESC LIMIT 100""",
                (rs, i) -> new RunView(rs.getObject(1, UUID.class), rs.getString(2), FeeCategory.valueOf(rs.getString(3)),
                        SplitRule.valueOf(rs.getString(4)), rs.getLong(5), rs.getObject(6, LocalDate.class), rs.getObject(7, LocalDate.class)),
                ctx.buildingId());
    }

    private List<Unit> loadUnits(UUID buildingId) {
        List<Unit> units = jdbc.query("SELECT id, resident_count, ownership_share FROM apartments WHERE building_id = ? ORDER BY number",
                (rs, i) -> new Unit(rs.getObject(1, UUID.class), rs.getInt(2), rs.getBigDecimal(3)), buildingId);
        if (units.isEmpty()) throw BusinessException.unprocessable("NO_APARTMENTS", "Create apartments first");
        return units;
    }

    private int insertCharges(UUID buildingId, UUID runId, String description, FeeCategory category, SplitRule rule,
                              long total, LocalDate due, LocalDate period, List<Unit> units) {
        List<Share> shares = SplitCalculator.split(total, rule, units);
        long sum = shares.stream().mapToLong(Share::amountMinor).sum();
        if (sum != total) throw new IllegalStateException("Split invariant violated: " + sum + " != " + total);   // aborts the tx
        jdbc.batchUpdate("""
                INSERT INTO unit_charges (building_id, apartment_id, charge_run_id, category, description, amount_minor, basis_value, due_date, period)
                VALUES (?,?,?,?,?,?,?,?,?)""", shares, 200, (ps, s) -> {
            ps.setObject(1, buildingId); ps.setObject(2, s.apartmentId()); ps.setObject(3, runId);
            ps.setString(4, category.name()); ps.setString(5, description); ps.setLong(6, s.amountMinor());
            ps.setBigDecimal(7, s.basis()); ps.setObject(8, due); ps.setObject(9, period);
        });
        return shares.size();
    }
}
