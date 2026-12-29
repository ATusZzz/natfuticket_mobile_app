package vn.natfuticket.gate.feature.events

import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.*
import java.net.URLEncoder
import java.math.BigDecimal
import java.time.Instant

data class Event(val id: Long, val title: String, val status: String, val startDate: String?,
    val endDate: String?, val venueName: String?, val city: String?, val showCount: Int,
    val totalTickets: Long, val soldTickets: Long, val revenue: BigDecimal?, val shows: List<Show>?,
    val endedAt: String? = null, val canCancel: Boolean? = null, val canAccessPaymentInfo: Boolean? = null,
    val hasPaymentInfo: Boolean? = null, val payoutStatus: String? = null, val canCheckIn: Boolean? = null,
    val nextCheckInChangeAt: String? = null) {
    fun gateOpen(slots: List<Show> = shows.orEmpty(), now: Instant = Instant.now()): Boolean {
        if (status != "PUBLISHED" || allowPaymentInfo) return false
        // A dashboard flag is a snapshot. Re-evaluate the schedule when it expires.
        if (canCheckIn == false && nextGateChange?.let { !now.isBefore(it) } != true) return false
        if (gateDeadline()?.let { !now.isBefore(it) } == true) return false
        return slots.any { it.canScanAt(now) }
    }
    val nextGateChange get() = nextCheckInChangeAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
    fun gateDeadline(): Instant? = (endedAt ?: endDate)?.let { runCatching { Instant.parse(it) }.getOrNull() }

    val allowCancel get() = canCancel ?: (status !in listOf("CANCELLED", "COMPLETED"))
    val allowPaymentInfo get() = canAccessPaymentInfo == true
    val missingPaymentInfo get() = allowPaymentInfo && hasPaymentInfo != true &&
        (payoutStatus == null || payoutStatus == "REJECTED")
}

data class PaymentBankInfo(
    val bankName: String,
    val accountHolderName: String,
    val accountNumber: String,
    val updatedAt: String? = null
) {
    override fun toString(): String =
        "PaymentBankInfo(bankName=$bankName, accountHolderName=***, accountNumber=***)"
}

data class PayoutSummary(
    val payoutCode: String?,
    val status: String?,
    val netAmount: BigDecimal?,
    val transferredAt: String?
)

data class OrganizerPaymentInfo(
    val eventId: Long,
    val eventStatus: String,
    val endedAt: String?,
    val eligiblePayoutAt: String?,
    val paymentInfo: PaymentBankInfo?,
    val payout: PayoutSummary?,
    val editable: Boolean
)

data class PaymentInfoForm(
    val bankName: String,
    val accountHolderName: String,
    val accountNumber: String
) {
    fun normalized() = PaymentInfoForm(
        bankName = bankName.trim(),
        accountHolderName = accountHolderName.trim(),
        accountNumber = accountNumber.trim()
    )

    fun validate(): String? {
        val bank = bankName.trim()
        val holder = accountHolderName.trim()
        val account = accountNumber.trim()
        return when {
            bank.isEmpty() -> "Vui lòng nhập tên ngân hàng."
            bank.length > 150 -> "Tên ngân hàng tối đa 150 ký tự."
            holder.isEmpty() -> "Vui lòng nhập tên chủ tài khoản."
            holder.length > 150 -> "Tên chủ tài khoản tối đa 150 ký tự."
            account.isEmpty() -> "Vui lòng nhập số tài khoản."
            !ACCOUNT_NUMBER_REGEX.matches(account) ->
                "Số tài khoản chỉ gồm chữ số 0-9, độ dài từ 1 đến 50 ký tự."
            else -> null
        }
    }

    override fun toString(): String =
        "PaymentInfoForm(bankName=${bankName.trim()}, accountHolderName=***, accountNumber=***)"

    companion object {
        private val ACCOUNT_NUMBER_REGEX = Regex("^[0-9]{1,50}$")
    }
}

fun maskAccountNumber(accountNumber: String): String {
    if (accountNumber.isEmpty()) return "—"
    if (accountNumber.length <= 4) return "•".repeat(accountNumber.length)
    val hidden = (accountNumber.length - 4).coerceIn(4, 12)
    return "•".repeat(hidden) + accountNumber.takeLast(4)
}

fun payoutStatusLabel(status: String?): String = when (status) {
    "PENDING" -> "Chờ thanh toán"
    "PROCESSING" -> "Đang xử lý"
    "COMPLETED" -> "Đã thanh toán"
    "REJECTED" -> "Cần kiểm tra lại"
    else -> "Chưa lập phiếu"
}
data class Show(val showId: Long, val showName: String, val startTime: String?,
    val venueName: String?, val city: String?, val status: String?, val ticketTypes: List<Kind>?,
    val endTime: String? = null) {
    val opensAt: Instant? get() {
        if (status != "SCHEDULED" && status != "ONGOING") return null
        val end = deadline ?: return null
        return runCatching { Instant.parse(startTime).takeIf { it.isBefore(end) }?.minusSeconds(12 * 3600L) }.getOrNull()
    }
    fun canScanAt(now: Instant) = opensAt?.let { !now.isBefore(it) } == true && !isClosed(now)
    val deadline get() = endTime?.let { runCatching { Instant.parse(it) }.getOrNull() }
    fun isClosed(now: Instant) = status == "CANCELLED" || status == "COMPLETED" ||
        deadline?.let { !now.isBefore(it) } == true
    val closed get() = isClosed(Instant.now())
    val closedLabel get() = if (status == "CANCELLED") "Đã hủy" else "Đã kết thúc"
}
data class Kind(val ticketTypeId: Long, val ticketTypeName: String, val soldQuantity: Long,
    val totalQuantity: Long, val heldQuantity: Long, val availableQuantity: Long, val status: String?)
data class Schedule(val shows: List<Show>)
data class Revenue(val totalRevenue: BigDecimal, val platformFee: BigDecimal, val netRevenue: BigDecimal)
data class Day(val day: String, val ticketsSold: Long)
data class Stats(val issuedTickets: Long, val soldTickets: Long, val checkedInTickets: Long, val dailySales: List<Day>)
data class Order(val bookingId: Long, val bookingCode: String, val contactName: String?, val bookingDate: String?,
    val status: String, val totalAmount: BigDecimal, val ticketQuantity: Long)
data class Orders(val items: List<Order>, val page: Int, val totalPages: Int)
data class Issued(val ticketCode: String, val ticketTypeName: String, val status: String, val checkInTime: String?)
data class Refund(val refundCode: String, val status: String, val amount: BigDecimal)
data class OrderDetail(val paymentMethod: String?, val tickets: List<Issued>, val refunds: List<Refund>)
data class Member(val accountId: Long, val fullName: String, val email: String, val active: Boolean)

class EventRepository(private val session: Session) {
    private val api = session.api
    private fun path(id: Long, suffix: String): String {
        check(session.role == Role.ORGANIZER)
        return "/api/organizer/events/$id/$suffix"
    }
    suspend fun events(): List<Event> {
        if (session.role == Role.STAFF) return listOf(api.read<Event>("/api/staff/event"))
        return api.read<Array<Event>>("/api/organizer/events").toList()
    }
    suspend fun shows(id: Long) = api.read<Schedule>(path(id,"ticket-sales-status")).shows
    suspend fun inventory(id: Long) = api.read<Schedule>(path(id,"ticket-quantity")).shows
    suspend fun revenue(id: Long) = api.read<Revenue>(path(id,"revenue"))
    suspend fun stats(id: Long) = api.read<Stats>(path(id,"statistics"))
    suspend fun orders(id: Long, page: Int, query: String) = api.read<Orders>(
        path(id, "bookings?page=$page&keyword=" + URLEncoder.encode(query.trim(), "UTF-8")))
    suspend fun detail(id: Long, order: Long) = api.read<OrderDetail>(path(id,"bookings/$order"))
    suspend fun staff(id: Long) = api.read<Array<Member>>(path(id,"staff")).toList()
    internal suspend fun createStaff(id: Long, registration: StaffRegistration) {
        api.post(path(id, "staff"), registration)
    }
    suspend fun deactivate(id: Long, member: Long) = api.post(path(id,"staff/$member/deactivate"))
    suspend fun resetPassword(id: Long, member: Long, password: String, confirmation: String) =
        api.post(path(id,"staff/$member/reset-password"), mapOf("newPassword" to password, "confirmPassword" to confirmation))
    suspend fun cancel(id: Long, reason: String) = api.post(path(id,"cancel"), mapOf("reason" to reason.trim()))
    suspend fun paymentInfo(id: Long) = api.read<OrganizerPaymentInfo>(path(id, "payment-info"))
    suspend fun savePaymentInfo(id: Long, form: PaymentInfoForm): OrganizerPaymentInfo {
        val body = api.put(path(id, "payment-info"), form.normalized())
        return api.gson.fromJson(body, OrganizerPaymentInfo::class.java)
            ?: throw ApiFailure(0, "Dữ liệu trả về không hợp lệ.")
    }
}
