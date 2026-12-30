package vn.natfuticket.gate

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.*
import vn.natfuticket.gate.feature.checkin.*
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.*
import vn.natfuticket.gate.feature.events.*
import java.util.concurrent.CopyOnWriteArrayList

class WorkspaceTest {
    @get:Rule val compose = createComposeRule()
    @Test fun qrSubmission() {
        val api = Api(transport = client)
        val session = Session(Profile(2, "Minh", "STAFF"), Role.STAFF, api)
        val e = api.gson.fromJson(event, Event::class.java)
        val vm = GateViewModel(session, e, e.shows.orEmpty())
        compose.runOnIdle {
            vm.select(e.shows!!.first())
            vm.acceptQr("A", false)
            Assert.assertTrue(vm.ui.value.qr)
            Assert.assertFalse(paths.contains("/api/check-in"))
            vm.submit()
            vm.acceptQr("B", true)
        }
        compose.waitUntil(5000) { vm.ui.value.outcome == GateOutcome.ACCEPTED }
        Assert.assertEquals(1, paths.count { it == "/api/check-in" })
        compose.runOnIdle { vm.acceptQr("A", true) }
        compose.waitUntil(5000) { vm.ui.value.outcome == GateOutcome.USED }
        compose.runOnIdle { vm.acceptQr("B", true) }
        compose.waitUntil(5000) { vm.ui.value.outcome == GateOutcome.UNCERTAIN }
        Assert.assertEquals(3, paths.count { it == "/api/check-in" })
    }

    @Test fun scanModes() {
        workspace(Role.STAFF)
        waitFor("Chọn suất diễn")
        compose.onNodeWithText("Chọn suất diễn").performClick()
        waitFor("Đêm một")
        compose.onNodeWithText("Đêm một").performClick()
        waitFor("Quét mã QR")
        compose.onNodeWithText("Quét mã QR").performScrollTo()
        capturePicker("gate_entry")
        compose.onNodeWithText("Quét mã QR").performClick()
        waitFor("QUÉT QR  ·  XÁC NHẬN TỪNG VÉ")
        compose.onNodeWithText("Đóng").performClick()
        compose.onNode(isToggleable()).assertIsOff().performClick()
        compose.onNodeWithText("Quét QR liên tục").performClick()
        waitFor("Âm bật")
        compose.onNodeWithText("Âm bật").performClick()
        compose.onNodeWithText("Âm tắt").assertExists()
        compose.onNodeWithText("Âm tắt").performClick()
        compose.onNodeWithText("Rung bật").performClick()
        compose.onNodeWithText("Rung tắt").assertExists()
        compose.onNodeWithText("Rung tắt").performClick()
        capturePicker("gate_camera")
        compose.onNodeWithText("Nhập mã vé").performClick()
        waitFor("Mã vé")
        Assert.assertFalse(paths.contains("/api/check-in"))
        compose.onNodeWithText("Mã vé").performTextInput("DEMO-01")
        compose.onNodeWithText("Xác nhận check-in").performScrollTo().performClick()
        waitFor("Check-in thành công")
        compose.onNodeWithText("Tiến độ check-in").performScrollTo()
        compose.onNodeWithText("Vé đã soát / hợp lệ").performScrollTo()
        capturePicker("gate_result")
    }

    @Test fun captureShowSelection() {
        workspace(Role.STAFF)
        waitFor("Chọn suất diễn")
        compose.onNodeWithText("Chọn suất diễn").performClick()
        waitFor("Đêm một")
        compose.onNodeWithText("Đang chọn").assertDoesNotExist()
        capturePicker("17_chon_suat_dien_soat_ve")
        compose.onNodeWithText("Đêm một").performClick()
        waitFor("Chuyển suất soát vé")
        compose.onNodeWithText("Chuyển suất soát vé").performScrollTo().performClick()
        compose.onNodeWithText("Đang chọn").assertIsSelected().assert(hasText("Đêm một"))
        compose.onNodeWithText("Đêm hai").assertIsNotSelected()
        capturePicker("18_suat_dang_chon")
        compose.onNodeWithText("Đêm hai").performClick()
        compose.onNodeWithText("Đang chọn").assertDoesNotExist()
        compose.onNodeWithText("Đêm hai").assertExists()
    }

    private fun capturePicker(name: String) {
        compose.waitForIdle()
        Thread.sleep(1000)
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        val dir = requireNotNull(instrumentation.targetContext.getExternalFilesDir(null))
        java.io.File(dir, "$name.png").outputStream().use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    private val paths = CopyOnWriteArrayList<String>()
    private val shows = """[{"showId":17,"showName":"Đêm một","startTime":"${java.time.Instant.now().plusSeconds(3600)}","endTime":"${java.time.Instant.now().plusSeconds(6600)}","venueName":"Nhà hát","status":"SCHEDULED"},{"showId":18,"showName":"Đêm hai","startTime":"${java.time.Instant.now().plusSeconds(7200)}","endTime":"${java.time.Instant.now().plusSeconds(10200)}","venueName":"Nhà hát","status":"SCHEDULED"}]"""
    private val event = """{"id":1,"title":"Hòa nhạc","status":"PUBLISHED","showCount":2,"shows":$shows}"""
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val path = chain.request().url.encodedPath
        paths.add(path)
        var status = 200
        val body = when (path) {
            "/api/auth/csrf" -> "{}"
            "/api/check-in" -> when (paths.count { it == path }) {
                1 -> """{"holderName":"Minh An","ticketTypeName":"VIP","showName":"Đêm một","checkInTime":"${java.time.Instant.now()}"}"""
                2 -> {
                    status = 409
                    """{"message":"Vé này đã được check-in trước đó."}"""
                }
                else -> throw java.io.IOException("Simulated connection loss")
            }
            "/api/staff/event" -> event
            "/api/organizer/events" -> "[$event]"
            "/api/organizer/events/1/staff" -> "[]"
            "/api/organizer/events/1/ticket-sales-status" -> """{"eventId":1,"shows":$shows}"""
            "/api/staff/event/check-in-progress", "/api/organizer/events/1/check-in-progress" ->
                if (paths.contains("/api/check-in")) """{"validTickets":10,"checkedInTickets":4,"remainingTickets":6,"percentage":40}"""
                else """{"validTickets":10,"checkedInTickets":3,"remainingTickets":7,"percentage":30}"""
            else -> error("Unexpected path $path")
        }
        Response.Builder().request(chain.request()).code(status).protocol(Protocol.HTTP_1_1)
            .apply { if (path == "/api/auth/csrf") header("Set-Cookie", "XSRF-TOKEN=test; Path=/") }
            .message("OK").body(body.toResponseBody()).build()
    }.build()
    private fun workspace(role: Role) {
        val session = Session(Profile(2, "Minh", role.name), role, Api(transport = client))
        compose.setContent { MaterialTheme(colorScheme = palette, typography = ticketTypography) { Workspace(session) {} } }
    }
    private fun waitFor(label: String) {
        compose.waitUntil(15000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun loginAndRecoveryWithMockOtp() {
        val recovery = object : RecoveryRepository {
            override suspend fun requestCode(input: String): PendingReset {
                Assert.assertEquals("staff@example.test", input)
                val now = java.time.Instant.now()
                return PendingReset(input, now.plusSeconds(300), now.plusSeconds(60))
            }
            override suspend fun reset(pending: PendingReset, otp: String, password: String, confirmation: String): String {
                Assert.assertEquals("012345", otp)
                Assert.assertEquals("Test1234", password)
                Assert.assertEquals(password, confirmation)
                return "Đã đặt lại mật khẩu."
            }
        }
        val vm = AuthViewModel { recovery }
        compose.setContent {
            MaterialTheme(colorScheme = palette, typography = ticketTypography) {
                LoginScreen(vm.ui.collectAsState().value, vm)
            }
        }
        compose.onNodeWithText("Đăng Ký").assertDoesNotExist()
        compose.onNodeWithContentDescription("Địa chỉ Email").performTextInput("staff@example.test")
        compose.onNodeWithContentDescription("Hiện mật khẩu").performClick()
        compose.onNodeWithContentDescription("Ẩn mật khẩu").assertExists()
        compose.onNodeWithText("Quên mật khẩu?").performScrollTo().performClick()
        compose.onNodeWithText("Gửi mã OTP").performScrollTo().performClick()
        waitFor("Mã OTP")
        compose.onNodeWithText("Gửi lại mã", substring = true).assertIsNotEnabled()
        compose.onNodeWithContentDescription("Mã OTP").performTextInput("012345")
        compose.onNodeWithContentDescription("Mật khẩu mới").performScrollTo().performTextInput("Test1234")
        compose.onNodeWithContentDescription("Xác nhận mật khẩu mới").performScrollTo().performTextInput("Test1234")
        compose.onNode(hasText("Đặt lại mật khẩu") and hasClickAction()).performScrollTo().performClick()
        waitFor("Đã đặt lại mật khẩu.")
        compose.onNodeWithText("Đăng Nhập").assertExists()
        compose.onNodeWithText("Test1234").assertDoesNotExist()
    }

    @Test fun staffSwitchClearsPendingCode() {
        workspace(Role.STAFF)
        waitFor("Chọn suất diễn")
        compose.onNodeWithText("Nhân viên").assertDoesNotExist()
        compose.onNodeWithText("Tạo tài khoản nhân viên").assertDoesNotExist()
        compose.onNodeWithText("Quét mã QR").assertDoesNotExist()
        compose.onNodeWithText("Chọn suất diễn").performClick()
        compose.onNodeWithText("Đêm một").performClick()
        waitFor("Mã vé")
        compose.onNodeWithText("Mã vé").performScrollTo().performTextInput("ABC")
        compose.onNodeWithText("Xác nhận check-in").assertIsEnabled()
        compose.onNodeWithText("Chuyển suất soát vé").performScrollTo().performClick()
        compose.onNodeWithText("Đêm hai").performClick()
        compose.onNodeWithText("ABC").assertDoesNotExist()
        compose.onNodeWithText("Xác nhận check-in").assertIsNotEnabled()
        compose.onNodeWithText("Toàn sự kiện").performScrollTo().performClick()
        waitFor("30%")
        Assert.assertTrue(paths.all { it.startsWith("/api/staff/") })
    }

    @Test fun organizerOpensStaffFormAndCanCancelWithoutPosting() {
        workspace(Role.ORGANIZER)
        waitFor("Quản lý sự kiện")
        compose.onNodeWithText("Quản lý sự kiện").performScrollTo().performClick()
        waitFor("Soát vé và xem tiến độ")
        compose.onNodeWithText("Nhân viên").assertIsDisplayed().performClick()
        waitFor("Tạo tài khoản nhân viên")
        compose.onNodeWithText("Tạo tài khoản nhân viên").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Họ tên").performTextInput("Nguyễn An")
        compose.onNodeWithText("Tạo tài khoản").performScrollTo().performClick()
        compose.onNodeWithText("Email không đúng định dạng.").assertExists()
        compose.onNodeWithText("Hủy").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Họ tên").assertDoesNotExist()
        Assert.assertEquals(1, paths.count { it.endsWith("/staff") })
        Assert.assertFalse(paths.contains("/api/auth/csrf"))
    }

    @Test fun staffFormValidatesConfirmationAndSubmitsNormalizedFields() {
        val created = CopyOnWriteArrayList<StaffRegistration>()
        val selected = Event(17, "Hòa nhạc", "PUBLISHED", null, null, null, null, 1, 0, 0, null, null)
        compose.setContent {
            MaterialTheme(colorScheme = palette, typography = ticketTypography) {
                CreateStaffDialog(selected, false, null, {}, {}) { created.add(it) }
            }
        }
        fun enter(label: String, value: String) {
            compose.onNodeWithContentDescription(label).performScrollTo().performTextReplacement(value)
        }
        enter("Họ tên", "Nguyễn An")
        enter("Email", "Staff@example.test")
        enter("Số điện thoại", "+84912345678")
        enter("Mật khẩu", "Test1234")
        enter("Xác nhận mật khẩu", "Test1235")
        compose.onNodeWithText("Tạo tài khoản").performScrollTo().performClick()
        compose.onNodeWithText("Xác nhận mật khẩu chưa khớp.").assertExists()
        Assert.assertTrue(created.isEmpty())
        enter("Xác nhận mật khẩu", "Test1234")
        compose.onNodeWithText("Tạo tài khoản").performScrollTo().performClick()
        compose.waitForIdle()
        Assert.assertEquals("staff@example.test", created.single().email)
        Assert.assertEquals("0912345678", created.single().phone)
    }

    @Test fun organizerCanOpenGateWithoutCreationControls() {
        workspace(Role.ORGANIZER)
        waitFor("Quản lý sự kiện")
        compose.onNodeWithText("Quản lý sự kiện").performScrollTo().performClick()
        waitFor("Soát vé và xem tiến độ")
        compose.onNodeWithText("Soát vé và xem tiến độ").performScrollTo().performClick()
        waitFor("30%")
        compose.onNodeWithText("Tất cả suất diễn").assertExists()
        compose.onNodeWithText("Tạo sự kiện").assertDoesNotExist()
        Assert.assertTrue(paths.all { it.startsWith("/api/organizer/") })
    }
}
