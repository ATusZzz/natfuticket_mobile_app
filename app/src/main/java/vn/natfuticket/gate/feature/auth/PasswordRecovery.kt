package vn.natfuticket.gate.feature.auth

import java.time.Instant
import vn.natfuticket.gate.core.Api
import vn.natfuticket.gate.core.ApiFailure

data class PendingReset(val email: String, val expiresAt: Instant, val resendAt: Instant)

private data class OtpReply(val email: String?, val expiresAt: String?, val resendAt: String?)
private data class ResetReply(val message: String?)

interface RecoveryRepository {
    suspend fun requestCode(input: String): PendingReset
    suspend fun reset(pending: PendingReset, otp: String, password: String, confirmation: String): String
}

class PasswordRecovery(private val api: Api) : RecoveryRepository {
    override suspend fun requestCode(input: String): PendingReset {
        val email = input.trim().lowercase()
        if (email.length > 254 || !Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""").matches(email)) {
            throw ApiFailure(400, "Vui lòng nhập địa chỉ email hợp lệ.")
        }
        val body = api.post("/api/auth/forgot-password", mapOf("email" to email))
        return try {
            val reply = api.gson.fromJson(body, OtpReply::class.java)
            require(reply.email == email)
            PendingReset(email, Instant.parse(reply.expiresAt), Instant.parse(reply.resendAt))
        } catch (_: RuntimeException) {
            throw ApiFailure(0, "Không nhận được thông tin OTP hợp lệ. Vui lòng thử lại.")
        }
    }

    override suspend fun reset(pending: PendingReset, otp: String, password: String, confirmation: String): String {
        val error = when {
            !Instant.now().isBefore(pending.expiresAt) -> "Mã OTP đã hết hạn. Vui lòng gửi lại mã."
            !Regex("[0-9]{6}").matches(otp) -> "Mã OTP phải gồm 6 chữ số."
            password.length !in 8..72 -> "Mật khẩu phải từ 8 đến 72 ký tự."
            password.toByteArray().size > 72 -> "Mật khẩu không được vượt quá 72 byte UTF-8."
            password.none { it in 'A'..'Z' } || password.none { it in 'a'..'z' } ||
                password.none { it in '0'..'9' } -> "Mật khẩu phải có chữ hoa, chữ thường và số."
            password != confirmation -> "Mật khẩu xác nhận không khớp."
            else -> null
        }
        if (error != null) throw ApiFailure(400, error)
        val body = api.post("/api/auth/reset-password", mapOf(
            "email" to pending.email, "otp" to otp, "password" to password, "confirmation" to confirmation
        ))
        return api.gson.fromJson(body, ResetReply::class.java)?.message?.takeIf { it.isNotBlank() }
            ?: throw ApiFailure(0, "Chưa nhận được kết quả. Vui lòng thử đăng nhập trước khi gửi lại.")
    }
}
