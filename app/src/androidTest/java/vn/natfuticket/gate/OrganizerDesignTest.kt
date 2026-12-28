package vn.natfuticket.gate

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Rule
import org.junit.Test
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.AuthState
import vn.natfuticket.gate.feature.auth.AuthViewModel
import vn.natfuticket.gate.feature.auth.LoginScreen
import vn.natfuticket.gate.feature.auth.Role
import vn.natfuticket.gate.feature.auth.Profile
import vn.natfuticket.gate.feature.auth.Session
import java.io.File

class OrganizerDesignTest {
    @get:Rule val compose = createComposeRule()

    private val event = """{"id":1,"title":"Đêm nhạc mùa đông","venueName":"Nhà hát Thành phố","city":"TP.HCM",
        "startDate":"2026-12-28T12:00:00Z","status":"PUBLISHED","showCount":1,"totalTickets":500,"soldTickets":320,"revenue":185600000}"""
    private val schedule = """{"shows":[{"showId":8,"showName":"Đêm nhạc chính","startTime":"2026-12-28T12:00:00Z",
        "venueName":"Nhà hát Thành phố","ticketTypes":[
        {"ticketTypeId":9,"ticketTypeName":"VIP","soldQuantity":100,"totalQuantity":100,"status":"SOLD_OUT"},
        {"ticketTypeId":10,"ticketTypeName":"Tiêu chuẩn","soldQuantity":220,"totalQuantity":400,"status":"OPEN","heldQuantity":5,"availableQuantity":175}]}]}"""
    private val orders = """{"page":0,"totalPages":2,"items":[
        {"bookingId":12,"bookingCode":"NFT202612280012","contactName":"Nguyễn Minh An","bookingDate":"2026-12-20T09:30:00Z",
        "ticketQuantity":2,"totalAmount":1200000,"status":"CONFIRMED"},
        {"bookingId":13,"bookingCode":"NFT202612280013","contactName":"Trần Hà","bookingDate":"2026-12-20T09:14:00Z",
        "ticketQuantity":1,"totalAmount":450000,"status":"PENDING"}]}"""
    private val detail = """{"paymentMethod":"SEPAY","tickets":[
        {"ticketCode":"VIP-000128","ticketTypeName":"VIP","status":"VALID"},
        {"ticketCode":"STD-000129","ticketTypeName":"Tiêu chuẩn","status":"CANCELLED"}],
        "refunds":[{"refundCode":"RF012","amount":450000,"status":"PROCESSING"}]}"""

    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val json = when (val route = chain.request().url.encodedPath.removePrefix("/api/organizer/events")) {
            "" -> "[$event]"
            "/1/ticket-sales-status", "/1/ticket-quantity" -> schedule
            "/1/bookings" -> orders
            "/1/bookings/12" -> detail
            "/1/revenue" -> """{"totalRevenue":185600000,"netRevenue":176320000,"platformFee":9280000}"""
            "/1/statistics" -> """{"issuedTickets":500,"soldTickets":320,"checkedInTickets":80,"dailySales":[
                {"day":"2026-12-20","ticketsSold":110},{"day":"2026-12-21","ticketsSold":160},{"day":"2026-12-22","ticketsSold":50}]}"""
            "/1/staff" -> """[{"accountId":2,"fullName":"Trần Minh Anh","email":"staff@example.test","active":true}]"""
            "/1/check-in-progress" -> """{"validTickets":320,"checkedInTickets":80,"remainingTickets":240,"percentage":25}"""
            else -> error("Unexpected route: $route")
        }
        Response.Builder().request(chain.request()).code(200).protocol(Protocol.HTTP_1_1)
            .message("OK").body(json.toResponseBody()).build()
    }.build()

    private fun screen(label: String, name: String) {
        compose.waitUntil(15000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        if (InstrumentationRegistry.getArguments().getString("captureDesign") == "true") {
            compose.mainClock.advanceTimeBy(400)
            compose.waitForIdle()
            val dir = requireNotNull(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null))
            val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun dialogShot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureDesign") != "true") return
        compose.waitForIdle()
        Thread.sleep(450)
        val runner = InstrumentationRegistry.getInstrumentation()
        val dir = requireNotNull(runner.targetContext.getExternalFilesDir(null))
        val bitmap = requireNotNull(runner.uiAutomation.takeScreenshot())
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun managementDialogsValidateAndDismissWithoutPosting() {
        val session = Session(Profile(1, "An", "ORGANIZER"), Role.ORGANIZER, Api(transport = client))
        compose.setContent { MaterialTheme(colorScheme = palette, typography = ticketTypography) { Workspace(session) {} } }
        fun open(text: String) {
            compose.waitUntil(15000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText(text).performScrollTo().performClick()
        }
        open("Quản lý sự kiện")
        open("Hủy sự kiện")
        compose.onNodeWithText("Xác nhận hủy").assertIsNotEnabled()
        dialogShot("11-cancel")
        compose.onNodeWithContentDescription("Lý do hủy").performTextInput("Thời tiết xấu")
        compose.onNodeWithText("Xác nhận hủy").assertIsEnabled()
        open("Quay lại")
        compose.onNodeWithText("Nhân viên").performClick()
        open("Vô hiệu hóa tài khoản")
        compose.onNodeWithText("Vô hiệu hóa").assertIsEnabled()
        dialogShot("10-disable")
        open("Quay lại")
        open("Đặt lại mật khẩu")
        compose.onNodeWithText("Lưu mật khẩu").assertIsNotEnabled()
        dialogShot("09-reset")
        compose.onNodeWithContentDescription("Mật khẩu mới").performTextInput("Test1234")
        compose.onNodeWithContentDescription("Xác nhận mật khẩu").performTextInput("Test1235")
        compose.onNodeWithText("Lưu mật khẩu").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Xác nhận mật khẩu").performTextReplacement("Test1234")
        compose.onNodeWithText("Lưu mật khẩu").assertIsEnabled()
        open("Quay lại")
        compose.onNodeWithText("Lưu mật khẩu").assertDoesNotExist()
    }

    @Test fun signInFormHasBrandAndRecoveryLink() {
        val vm = AuthViewModel()
        compose.setContent {
            MaterialTheme(colorScheme = palette, typography = ticketTypography) {
                androidx.compose.material3.Surface(color = Cream) { LoginScreen(AuthState(), vm) }
            }
        }
        screen("NATFU Ticket", "00-login")
        compose.onNodeWithText("Quên mật khẩu?").assertExists()
    }

    @Test fun navigateOrganizerSectionsAndInspectBooking() {
        val session = Session(Profile(1, "An", "ORGANIZER"), Role.ORGANIZER, Api(transport = client))
        compose.setContent { MaterialTheme(colorScheme = palette, typography = ticketTypography) { Workspace(session) {} } }
        screen("Quản lý sự kiện", "01-events")
        compose.onNodeWithText("Quản lý sự kiện").performScrollTo().performClick()
        screen("Soát vé và xem tiến độ", "02-overview")
        compose.onNodeWithText("Vé").performClick()
        screen("Còn trống  175", "03-sales")
        compose.onNodeWithText("Hết vé").assertExists()
        compose.onNodeWithText("Đơn vé").performClick()
        screen("NFT202612280012", "04-bookings")
        compose.onNodeWithText("Đã xác nhận (1)").performClick()
        compose.onNodeWithText("NFT202612280013").assertDoesNotExist()
        compose.onNodeWithText("NFT202612280012").performClick()
        screen("VIP-000128", "05-detail")
        compose.onNodeWithText("RF012").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Quay lại").performClick()
        compose.onNodeWithText("Doanh thu").performClick()
        screen("Vé bán theo ngày", "06-report")
        compose.onNodeWithText("Nhân viên").performClick()
        screen("Trần Minh Anh", "07-staff")
        compose.onNodeWithText("Tổng quan").performClick()
        screen("Soát vé và xem tiến độ", "02-overview")
        compose.onNodeWithText("Soát vé và xem tiến độ").performScrollTo().performClick()
        screen("25%", "08-checkin")
    }
}
