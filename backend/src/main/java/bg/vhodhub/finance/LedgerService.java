package bg.vhodhub.finance;

import bg.vhodhub.security.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;

@Service
public class LedgerService {
    /** For TENANT, allocated/outstanding are null: they may see the fee, not the owner's payment status. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ChargeLine(UUID chargeId, FeeCategory category, String description, long amountMinor,
                             Long allocatedMinor, Long outstandingMinor, LocalDate dueDate, LocalDate period) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Ledger(UUID apartmentId, Long chargedMinor, Long paidMinor, Long balanceMinor, Long overdueMinor, List<ChargeLine> charges) {}
    public record BalanceRow(UUID apartmentId, String number, long chargedMinor, long paidMinor, long balanceMinor, long overdueMinor) {}
    public record FundSummary(long repairCollectedMinor, long repairSpentMinor, long repairBalanceMinor) {}

    private final JdbcTemplate jdbc;
    private final UnitAccessGuard guard;
    public LedgerService(JdbcTemplate jdbc, UnitAccessGuard guard) { this.jdbc = jdbc; this.guard = guard; }

    public Ledger ledger(ActiveContext ctx, UUID apartmentId) {
        guard.require(ctx, apartmentId);                                   // OWNER/TENANT => own apartment only; MANAGER => must be in building
        boolean tenant = ctx.role() == Role.TENANT;
        if (tenant) {
            Boolean visible = jdbc.queryForObject("SELECT tenant_can_view_fees FROM apartments WHERE id = ?", Boolean.class, apartmentId);
            if (!Boolean.TRUE.equals(visible)) throw new AccessDeniedException("Fees hidden from tenants");
        }
        List<ChargeLine> lines = jdbc.query("""
                SELECT charge_id, category, description, amount_minor, allocated_minor, outstanding_minor, due_date, period
                FROM unit_charge_status WHERE building_id = ? AND apartment_id = ?""" + (tenant ? " AND category = 'OPERATIONAL'" : "") +
                " ORDER BY due_date DESC, description",
                (rs, i) -> new ChargeLine(rs.getObject(1, UUID.class), FeeCategory.valueOf(rs.getString(2)), rs.getString(3), rs.getLong(4),
                        tenant ? null : rs.getLong(5), tenant ? null : rs.getLong(6), rs.getObject(7, LocalDate.class), rs.getObject(8, LocalDate.class)),
                ctx.buildingId(), apartmentId);
        if (tenant) return new Ledger(apartmentId, null, null, null, null, lines);

        return jdbc.queryForObject("SELECT charged_minor, paid_minor, balance_minor, overdue_minor FROM apartment_balances WHERE apartment_id = ?",
                (rs, i) -> new Ledger(apartmentId, rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), lines), apartmentId);
    }

    public List<BalanceRow> balances(ActiveContext ctx, boolean overdueOnly) {
        return jdbc.query("""
                SELECT b.apartment_id, a.number, b.charged_minor, b.paid_minor, b.balance_minor, b.overdue_minor
                FROM apartment_balances b JOIN apartments a ON a.id = b.apartment_id
                WHERE b.building_id = ?""" + (overdueOnly ? " AND b.overdue_minor > 0" : "") + " ORDER BY a.number",
                (rs, i) -> new BalanceRow(rs.getObject(1, UUID.class), rs.getString(2), rs.getLong(3), rs.getLong(4), rs.getLong(5), rs.getLong(6)),
                ctx.buildingId());
    }

    public FundSummary fund(ActiveContext ctx) {
        return jdbc.queryForObject("SELECT repair_collected_minor, repair_spent_minor FROM building_fund_summary WHERE building_id = ?",
                (rs, i) -> new FundSummary(rs.getLong(1), rs.getLong(2), rs.getLong(1) - rs.getLong(2)), ctx.buildingId());
    }
}
