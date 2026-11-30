package bg.vhodhub.shared.repo

import bg.vhodhub.shared.api.*
import io.ktor.client.request.parameter

class FinanceRepository(private val api: ApiExecutor) {
    // manager
    suspend fun templates(): Result<List<TemplateView>> = api.get("$V1/finance/fee-templates")
    suspend fun createTemplate(req: TemplateRequest): Result<IdResponse> = api.post<TemplateRequest, IdResponse>("$V1/finance/fee-templates", req)
    suspend fun deactivateTemplate(id: Id): Result<Unit> = api.delete("$V1/finance/fee-templates/$id")
    suspend fun generateMonthly(period: String): Result<GenerationResult> = api.post<MonthlyRequest, GenerationResult>("$V1/finance/charge-runs/monthly", MonthlyRequest(period))
    suspend fun createOneOff(req: OneOffRequest): Result<RunSummary> = api.post<OneOffRequest, RunSummary>("$V1/finance/charge-runs/one-off", req)
    suspend fun runs(): Result<List<RunView>> = api.get("$V1/finance/charge-runs")
    suspend fun recordPayment(req: PaymentRequest): Result<PaymentResult> = api.post<PaymentRequest, PaymentResult>("$V1/finance/payments", req)
    suspend fun balances(overdueOnly: Boolean = false): Result<List<BalanceRow>> = api.get("$V1/finance/balances") { parameter("overdueOnly", overdueOnly) }

    // residents (+ manager)
    suspend fun ledger(apartmentId: Id): Result<Ledger> = api.get("$V1/finance/apartments/$apartmentId/ledger")
    suspend fun payments(apartmentId: Id): Result<List<PaymentView>> = api.get("$V1/finance/apartments/$apartmentId/payments")
    suspend fun fund(): Result<FundSummary> = api.get("$V1/finance/fund")
}
