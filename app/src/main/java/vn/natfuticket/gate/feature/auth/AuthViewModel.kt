package vn.natfuticket.gate.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.time.Instant
import vn.natfuticket.gate.core.*

enum class Role { ORGANIZER, STAFF }
data class Profile(val accountId: Long, val fullName: String?, val role: String)
data class Session(val profile: Profile, val role: Role, val api: Api)
enum class AuthStep { LOGIN, REQUEST_CODE, RESET }
data class AuthState(
    val session: Session? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val step: AuthStep = AuthStep.LOGIN,
    val pending: PendingReset? = null,
    val notice: String? = null,
    val blocked: Boolean = false
)

class AuthRepository(private val api: Api) {
    suspend fun login(email: String, password: String): Session {
        api.post("/api/auth/login", mapOf("email" to email.trim(), "password" to password))
        val profile = api.read<Profile>("/api/auth/me")
        val role = Role.entries.find { it.name == profile.role }
        if (role == null) {
            runCatching { api.post("/api/auth/logout") }
            api.close()
            throw ApiFailure(403, "Ứng dụng chỉ dành cho Nhà tổ chức và Nhân viên soát vé. Vui lòng sử dụng trang web NATFU Ticket.")
        }
        return Session(profile, role, api)
    }
}

class AuthViewModel(private val recoveryFactory: (Api) -> RecoveryRepository = ::PasswordRecovery) : ViewModel() {
    private val state = MutableStateFlow(AuthState())
    val ui = state.asStateFlow()

    fun startRecovery() {
        if (!state.value.busy && state.value.session == null) state.value = AuthState(step = AuthStep.REQUEST_CODE)
    }

    fun returnToLogin() {
        if (!state.value.busy && state.value.session == null) state.value = AuthState()
    }

    fun clearMessage() {
        val current = state.value
        if (!current.blocked && (current.error != null || current.notice != null)) {
            state.value = current.copy(error = null, notice = null)
        }
    }

    fun requestCode(email: String) {
        val current = state.value
        if (current.step == AuthStep.LOGIN) return
        val pending = current.pending
        if (pending != null && Instant.now().isBefore(pending.resendAt)) return
        recover {
            val reset = it.requestCode(pending?.email ?: email)
            AuthState(step = AuthStep.RESET, pending = reset)
        }
    }

    fun resetPassword(otp: String, password: String, confirmation: String) {
        val pending = state.value.pending ?: return
        if (state.value.blocked) return
        recover(blockOnLimit = true) {
            AuthState(notice = it.reset(pending, otp, password, confirmation))
        }
    }

    private fun recover(blockOnLimit: Boolean = false, action: suspend (RecoveryRepository) -> AuthState) {
        val current = state.value
        if (current.busy || current.session != null) return
        state.value = current.copy(busy = true, error = null)
        viewModelScope.launch {
            val api = Api()
            try {
                state.value = action(recoveryFactory(api))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                val limited = blockOnLimit && (e as? ApiFailure)?.status == 429
                state.value = current.copy(error = e.userMessage(), blocked = current.blocked || limited)
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { api.close() }
            }
        }
    }

    fun login(email: String, password: String) {
        if (state.value.busy || state.value.session != null || state.value.step != AuthStep.LOGIN) return
        if (email.isBlank() || password.isBlank()) {
            state.value = AuthState(error = "Vui lòng nhập email và mật khẩu.")
            return
        }
        state.value = AuthState(busy = true)
        viewModelScope.launch {
            val api = Api()
            try {
                val session = AuthRepository(api).login(email, password)
                api.expired = {
                    viewModelScope.launch {
                        if (state.value.session?.api === api) {
                            state.value = AuthState(error = "Phiên đã hết hạn. Vui lòng đăng nhập lại.")
                            api.expired = {}
                            withContext(NonCancellable + Dispatchers.IO) { api.close() }
                        }
                    }
                }
                state.value = AuthState(session)
            } catch (e: Exception) {
                withContext(NonCancellable + Dispatchers.IO) { api.close() }
                if (e is CancellationException) throw e
                state.value = AuthState(error = e.userMessage())
            }
        }
    }
    fun logout() {
        val api = state.value.session?.api ?: return
        state.value = AuthState()
        api.expired = {}
        viewModelScope.launch {
            try { runCatching { api.post("/api/auth/logout") } } finally {
                withContext(NonCancellable + Dispatchers.IO) { api.close() }
            }
        }
    }
    override fun onCleared() {
        state.value.session?.api?.let { api ->
            api.expired = {}
            kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { api.close() }
        }
    }
}
