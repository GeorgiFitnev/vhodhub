package bg.vhodhub.finance;

import bg.vhodhub.common.*;
import bg.vhodhub.security.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
public class PaymentService {
    public enum Method { CASH, BANK_TRANSFER }
    public record RecordPayment(UUID apartmentId, long amountMinor, Method method, LocalDate paidOn, String reference) {}
    public record PaymentResult(UUID paymentId, long amountMinor, long allocatedMinor, long creditMinor, List<Allocation> allocations) {}
    public record Allocation(UUID chargeId, long amountMinor) {}
    public record PaymentView(UUID id, long amountMinor, Method method, String status, LocalDate paidOn, String reference) {}

    private final JdbcTemplate jdbc;
    private final UnitAccessGuard guard;
    private final AuditLog audit;
    public PaymentService(JdbcTemplate jdbc, UnitAccessGuard guard, AuditLog audit) { this.jdbc = jdbc; this.guard = guard; this.audit = audit; }

    /**
     * Manager records a cash/bank payment => immediately CONFIRMED and FIFO-allocated to the oldest outstanding charges.
     * Any surplus stays as credit (negative balance). The apartment row lock serialises concurrent payments for one unit,
     * so two simultaneous requests can never allocate the same outstanding cents twice.
     */
    @Transactional
    public PaymentResult record(ActiveContext ctx, RecordPayment r) {
        guard.require(ctx, r.apartmentId());
        if (r.paidOn().isAfter(LocalDate.now().plusDays(1))) throw BusinessException.unprocessable("PAID_ON_IN_FUTURE", "paidOn is in the future");

        jdbc.queryForObject("SELECT id FROM apartments WHERE id = ? AND building_id = ? FOR UPDATE", UUID.class, r.apartmentId(), ctx.buildingId());

        UUID paymentId = jdbc.queryForObject("""
                INSERT INTO payments (building_id, apartment_id, amount_minor, method, status, paid_on, reference,
                                      submitted_by_user_id, reviewed_by_user_id, reviewed_at)
                VALUES (?,?,?,?,'CONFIRMED',?,?,?,?, now()) RETURNING id""", UUID.class,
                ctx.buildingId(), r.apartmentId(), r.amountMinor(), r.method().name(), r.paidOn(), r.reference(), ctx.userId(), ctx.userId());

        record Open(UUID chargeId, long outstanding) {}
        List<Open> open = jdbc.query("""
                SELECT charge_id, outstanding_minor FROM unit_charge_status
                WHERE apartment_id = ? AND outstanding_minor > 0 ORDER BY due_date, charge_id""",
                (rs, i) -> new Open(rs.getObject(1, UUID.class), rs.getLong(2)), r.apartmentId());

        long left = r.amountMinor();
        List<Allocation> allocations = new ArrayList<>();
        for (Open o : open) {
            if (left == 0) break;
            long take = Math.min(left, o.outstanding());
            allocations.add(new Allocation(o.chargeId(), take));
            left -= take;
        }
        if (!allocations.isEmpty())
            jdbc.batchUpdate("INSERT INTO payment_allocations (payment_id, charge_id, amount_minor) VALUES (?,?,?)", allocations, 100,
                    (ps, a) -> { ps.setObject(1, paymentId); ps.setObject(2, a.chargeId()); ps.setLong(3, a.amountMinor()); });

        audit.record(ctx, "PAYMENT_RECORDED", "payment", paymentId,
                Map.of("apartmentId", r.apartmentId().toString(), "amount", r.amountMinor(), "method", r.method().name()));
        return new PaymentResult(paymentId, r.amountMinor(), r.amountMinor() - left, left, allocations);
    }

    public List<PaymentView> list(ActiveContext ctx, UUID apartmentId) {
        guard.require(ctx, apartmentId);
        return jdbc.query("""
                SELECT id, amount_minor, method, status, paid_on, reference FROM payments
                WHERE building_id = ? AND apartment_id = ? ORDER BY paid_on DESC, created_at DESC LIMIT 200""",
                (rs, i) -> new PaymentView(rs.getObject(1, UUID.class), rs.getLong(2), Method.valueOf(rs.getString(3)),
                        rs.getString(4), rs.getObject(5, LocalDate.class), rs.getString(6)),
                ctx.buildingId(), apartmentId);
    }
}
