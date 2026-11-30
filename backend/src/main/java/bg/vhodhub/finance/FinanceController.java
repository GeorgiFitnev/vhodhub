package bg.vhodhub.finance;

import bg.vhodhub.finance.ChargeService.*;
import bg.vhodhub.finance.FeeTemplateService.*;
import bg.vhodhub.finance.LedgerService.*;
import bg.vhodhub.finance.PaymentService.*;
import bg.vhodhub.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static bg.vhodhub.security.Role.*;

/** PORTER is absent from every @RequiresRole here, and /api/v1/finance/** is outside the porter zone. */
@RestController
@RequestMapping("/api/v1/finance")
@RequiresRole(MANAGER)
class FinanceController {
    record TemplateRequest(@NotBlank @Size(max = 120) String name, @NotNull FeeCategory category, @NotNull SplitRule splitRule,
                           @Positive long totalAmountMinor, @NotNull LocalDate startPeriod, LocalDate endPeriod) {}
    record MonthlyRequest(@NotNull YearMonth period) {}
    record OneOffRequest(@NotBlank @Size(max = 120) String name, @NotNull FeeCategory category, @NotNull SplitRule splitRule,
                         @Positive long totalAmountMinor, @NotNull LocalDate dueDate) {}
    record PaymentRequest(@NotNull UUID apartmentId, @Positive long amountMinor, @NotNull Method method,
                          @NotNull LocalDate paidOn, @Size(max = 140) String reference) {}

    private final FeeTemplateService templates;
    private final ChargeService charges;
    private final PaymentService payments;
    private final LedgerService ledger;

    FinanceController(FeeTemplateService t, ChargeService c, PaymentService p, LedgerService l) { templates = t; charges = c; payments = p; ledger = l; }

    // ---- manager-only
    @PostMapping("/fee-templates") @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> createTemplate(ActiveContext ctx, @Valid @RequestBody TemplateRequest r) {
        return Map.of("id", templates.create(ctx, new TemplateData(r.name(), r.category(), r.splitRule(), r.totalAmountMinor(), r.startPeriod(), r.endPeriod())));
    }
    @GetMapping("/fee-templates") List<TemplateView> listTemplates(ActiveContext ctx) { return templates.list(ctx); }
    @DeleteMapping("/fee-templates/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void deactivate(ActiveContext ctx, @PathVariable UUID id) { templates.deactivate(ctx, id); }

    @PostMapping("/charge-runs/monthly") @ResponseStatus(HttpStatus.CREATED)
    GenerationResult generate(ActiveContext ctx, @Valid @RequestBody MonthlyRequest r) { return charges.generateMonthly(ctx, r.period()); }
    @PostMapping("/charge-runs/one-off") @ResponseStatus(HttpStatus.CREATED)
    RunSummary oneOff(ActiveContext ctx, @Valid @RequestBody OneOffRequest r) {
        return charges.createOneOff(ctx, new OneOff(r.name(), r.category(), r.splitRule(), r.totalAmountMinor(), r.dueDate()));
    }
    @GetMapping("/charge-runs") List<RunView> runs(ActiveContext ctx) { return charges.recentRuns(ctx); }

    @PostMapping("/payments") @ResponseStatus(HttpStatus.CREATED)
    PaymentResult recordPayment(ActiveContext ctx, @Valid @RequestBody PaymentRequest r) {
        return payments.record(ctx, new RecordPayment(r.apartmentId(), r.amountMinor(), r.method(), r.paidOn(), r.reference()));
    }
    @GetMapping("/balances")
    List<BalanceRow> balances(ActiveContext ctx, @RequestParam(defaultValue = "false") boolean overdueOnly) { return ledger.balances(ctx, overdueOnly); }

    // ---- residents (row scope enforced in services via UnitAccessGuard)
    @GetMapping("/apartments/{id}/ledger") @RequiresRole({MANAGER, OWNER, TENANT})
    Ledger ledger(ActiveContext ctx, @PathVariable UUID id) { return ledger.ledger(ctx, id); }

    @GetMapping("/apartments/{id}/payments") @RequiresRole({MANAGER, OWNER})
    List<PaymentView> payments(ActiveContext ctx, @PathVariable UUID id) { return payments.list(ctx, id); }

    @GetMapping("/fund") @RequiresRole({MANAGER, OWNER})
    FundSummary fund(ActiveContext ctx) { return ledger.fund(ctx); }
}
