package vn.natfuticket.gate

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.*
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.*
import vn.natfuticket.gate.feature.events.*
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class PaymentInfoUiTest {
    @get:Rule val compose = createComposeRule()

    private fun saveShot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureShots") != "true") return
        compose.waitForIdle()
        val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null) ?: return
        dir.mkdirs()
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(label: String, substring: Boolean = false) {
        compose.waitUntil(15000) {
            compose.onAllNodesWithText(label, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun organizerReplacesCancelWithPaymentInfoSavesLeadingZerosAndHidesReminder() {
        val savedJson = AtomicReference<String?>(null)
        val shows = """[{"showId":17,"showName":"Đêm chung kết","startTime":"2026-12-20T12:00:00Z","venueName":"Nhà hát","status":"COMPLETED"}]"""
        val completedEvent = """{"id":21,"title":"Đêm nhạc mùa đông 2026","status":"COMPLETED","showCount":1,"totalTickets":500,"soldTickets":480,"revenue":480000000,"canCancel":false,"canAccessPaymentInfo":true,"hasPaymentInfo":false,"shows":$shows}"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            when {
                path == "/api/auth/csrf" -> Response.Builder().request(req).code(204).protocol(Protocol.HTTP_1_1)
                    .message("No Content").addHeader("Set-Cookie", "XSRF-TOKEN=ui-csrf; Path=/")
                    .body("".toResponseBody()).build()
                path == "/api/organizer/events" -> Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1)
                    .message("OK").body("[$completedEvent]".toResponseBody()).build()
                path == "/api/organizer/events/21/ticket-sales-status" -> Response.Builder().request(req).code(200)
                    .protocol(Protocol.HTTP_1_1).message("OK").body("""{"eventId":21,"shows":$shows}""".toResponseBody()).build()
                path == "/api/organizer/events/21/payment-info" && req.method == "GET" -> {
                    val info = savedJson.get() ?: "null"
                    Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1).message("OK")
                        .body("""{"eventId":21,"eventStatus":"COMPLETED","endedAt":"2026-12-20T15:00:00Z","eligiblePayoutAt":"2026-12-22T15:00:00Z","paymentInfo":$info,"payout":null,"editable":true}""".toResponseBody()).build()
                }
                path == "/api/organizer/events/21/payment-info" && req.method == "PUT" -> {
                    val body = """{"bankName":"Vietcombank","accountHolderName":"NGUYỄN VĂN A","accountNumber":"001234567890","updatedAt":"2026-12-21T10:00:00Z"}"""
                    savedJson.set(body)
                    Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1).message("OK")
                        .body("""{"eventId":21,"eventStatus":"COMPLETED","endedAt":"2026-12-20T15:00:00Z","eligiblePayoutAt":"2026-12-22T15:00:00Z","paymentInfo":$body,"payout":null,"editable":true}""".toResponseBody()).build()
                }
                else -> error("Unexpected $path")
            }
        }.build()

        val session = Session(Profile(2, "Minh", "ORGANIZER"), Role.ORGANIZER, Api(transport = client))
        compose.setContent { MaterialTheme(colorScheme = palette, typography = ticketTypography) { Workspace(session) {} } }

        waitFor("Quản lý sự kiện")
        compose.onNodeWithText("Quản lý sự kiện").performScrollTo().performClick()
        waitFor("Thông tin nhận tiền")

        // Không còn nút Hủy sự kiện; hiển thị banner nhắc nhở
        compose.onNodeWithText("Hủy sự kiện").assertDoesNotExist()
        compose.onNodeWithText("Soát vé và xem tiến độ").assertDoesNotExist()
        compose.onNodeWithText("Xem tiến độ check-in").assertExists()
        compose.onNodeWithText("Vui lòng bổ sung thông tin tài khoản ngân hàng", substring = true).assertExists()
        saveShot("mobile_overview_payment_info")

        // Mở dialog Thông tin nhận tiền
        compose.onNodeWithText("Thông tin nhận tiền").performScrollTo().performClick()
        waitFor("Thông tin nhận tiền và đối soát")
        compose.onNodeWithText("Chưa lập phiếu").assertExists()
        saveShot("mobile_payment_form")

        // Validate lỗi số tài khoản chứa chữ cái
        compose.onNodeWithContentDescription("Tên ngân hàng").performScrollTo().performTextInput("Vietcombank")
        compose.onNodeWithContentDescription("Tên chủ tài khoản").performScrollTo().performTextInput("NGUYỄN VĂN A")
        compose.onNodeWithContentDescription("Số tài khoản").performScrollTo().performTextInput("123ABC")
        compose.onNodeWithText("Lưu thông tin").performScrollTo().performClick()
        compose.onNodeWithText("Số tài khoản chỉ gồm chữ số 0-9", substring = true).assertExists()

        // Nhập đúng số tài khoản có số 0 ở đầu và lưu
        compose.onNodeWithContentDescription("Số tài khoản").performScrollTo().performTextReplacement("001234567890")
        compose.onNodeWithText("Lưu thông tin").performScrollTo().performClick()
        waitFor("Đã lưu thông tin tài khoản nhận tiền thành công.")

        // Che số tài khoản & bật nút Hiện
        compose.onNodeWithText("••••••••7890").assertExists()
        compose.onNodeWithText("Hiện").performScrollTo().performClick()
        compose.onNodeWithText("001234567890").assertExists()

        // Đóng dialog -> banner nhắc bổ sung biến mất
        compose.onAllNodesWithText("Đóng").onFirst().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Vui lòng bổ sung thông tin tài khoản ngân hàng", substring = true).assertDoesNotExist()
    }

    @Test fun lockedCompletedPayoutIsReadOnlyAndConflict409Reloads() {
        val locked = AtomicBoolean(false)
        val shows = """[{"showId":17,"showName":"Đêm 1","startTime":"2026-12-10T12:00:00Z","venueName":"Nhà hát","status":"COMPLETED"}]"""
        val eventJson = """{"id":22,"title":"Gala Cuối Năm 2026","status":"COMPLETED","showCount":1,"totalTickets":100,"soldTickets":100,"revenue":100000000,"canCancel":false,"canAccessPaymentInfo":true,"hasPaymentInfo":true,"payoutStatus":"PENDING","shows":$shows}"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            when {
                path == "/api/auth/csrf" -> Response.Builder().request(req).code(204).protocol(Protocol.HTTP_1_1)
                    .message("No Content").addHeader("Set-Cookie", "XSRF-TOKEN=ui-csrf; Path=/")
                    .body("".toResponseBody()).build()
                path == "/api/organizer/events" -> Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1)
                    .message("OK").body("[$eventJson]".toResponseBody()).build()
                path == "/api/organizer/events/22/ticket-sales-status" -> Response.Builder().request(req).code(200)
                    .protocol(Protocol.HTTP_1_1).message("OK").body("""{"eventId":22,"shows":$shows}""".toResponseBody()).build()
                path == "/api/organizer/events/22/payment-info" && req.method == "GET" -> {
                    val payoutJson = if (locked.get()) {
                        """{"payoutCode":"NATFUP22","status":"COMPLETED","netAmount":95000000,"transferredAt":"2026-12-23T03:00:00Z"}"""
                    } else "null"
                    Response.Builder().request(req).code(200).protocol(Protocol.HTTP_1_1).message("OK")
                        .body("""{"eventId":22,"eventStatus":"COMPLETED","endedAt":"2026-12-10T15:00:00Z","eligiblePayoutAt":"2026-12-12T15:00:00Z","paymentInfo":{"bankName":"BIDV","accountHolderName":"GALA ORG","accountNumber":"00555666777","updatedAt":"2026-12-11T09:00:00Z"},"payout":$payoutJson,"editable":${!locked.get()}}""".toResponseBody()).build()
                }
                path == "/api/organizer/events/22/payment-info" && req.method == "PUT" -> {
                    locked.set(true)
                    Response.Builder().request(req).code(409).protocol(Protocol.HTTP_1_1).message("Conflict")
                        .body("""{"message":"Thông tin nhận tiền đã được khóa do phiếu thanh toán đã được lập."}""".toResponseBody()).build()
                }
                else -> error("Unexpected $path")
            }
        }.build()

        val session = Session(Profile(2, "Minh", "ORGANIZER"), Role.ORGANIZER, Api(transport = client))
        compose.setContent { MaterialTheme(colorScheme = palette, typography = ticketTypography) { Workspace(session) {} } }

        waitFor("Quản lý sự kiện")
        compose.onNodeWithText("Quản lý sự kiện").performScrollTo().performClick()
        waitFor("Thông tin nhận tiền")
        compose.onNodeWithText("Thông tin nhận tiền").performScrollTo().performClick()
        waitFor("Chỉnh sửa")
        saveShot("android_thong_tin_nhan_tien_doi_soat")

        compose.onNodeWithText("Chỉnh sửa").performScrollTo().performClick()
        waitFor("Lưu thông tin")
        compose.waitForIdle()
        Thread.sleep(1200)
        saveShot("android_cap_nhat_thong_tin_nhan_tien")
        compose.onNodeWithText("Lưu thông tin").performScrollTo().performClick()

        // Nhận 409 -> tự tải lại sang Đã thanh toán và khóa chỉnh sửa
        waitFor("Đã thanh toán")
        compose.onNodeWithText("NATFUP22").assertExists()
        compose.onNodeWithText("Chỉnh sửa").assertDoesNotExist()
        compose.onNodeWithText("phiếu thanh toán đã được lập", substring = true).assertDoesNotExist()
        compose.onNodeWithText("đã được khóa chỉnh sửa vì phiếu đối soát", substring = true).assertExists()
        saveShot("mobile_payment_completed")
    }

    @Test fun refreshesEventFlagsAtShowEndWithoutReopeningTheScreen() {
        val counter = java.util.concurrent.atomic.AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val json = when (request.url.encodedPath) {
                "/api/organizer/events" -> {
                    val accessible = counter.incrementAndGet() > 1
                    val end = java.time.Instant.now().plusSeconds(2)
                    """[{"id":27,"title":"Live","status":"PUBLISHED","endedAt":"$end","canCancel":${!accessible},"canAccessPaymentInfo":$accessible,"hasPaymentInfo":false}]"""
                }
                "/api/organizer/events/27/ticket-sales-status" -> """{"eventId":27,"shows":[]}"""
                else -> error("Unexpected request")
            }
            Response.Builder().request(request).code(200).protocol(Protocol.HTTP_1_1)
                .message("OK").body(json.toResponseBody()).build()
        }.build()
        val session = Session(Profile(2, "Minh", "ORGANIZER"), Role.ORGANIZER, Api(transport = client))
        compose.setContent { MaterialTheme(colorScheme = palette, typography = ticketTypography) { Workspace(session) {} } }
        waitFor("Quản lý sự kiện")
        compose.onNodeWithText("Quản lý sự kiện").performScrollTo().performClick()
        waitFor("Thông tin nhận tiền")
        compose.onNodeWithText("Hủy sự kiện").assertDoesNotExist()
        Assert.assertTrue(counter.get() >= 2)
    }

    @Test fun staffNeverSeesPaymentInfoControls() {
        val paths = CopyOnWriteArrayList<String>()
        val shows = """[{"showId":17,"showName":"Đêm một","startTime":"2026-12-20T12:00:00Z","venueName":"Nhà hát","status":"COMPLETED"},{"showId":18,"showName":"Đêm hai","startTime":"2026-12-21T12:00:00Z","venueName":"Nhà hát","status":"COMPLETED"}]"""
        val eventJson = """{"id":21,"title":"Đêm nhạc","status":"COMPLETED","showCount":2,"canAccessPaymentInfo":true,"shows":$shows}"""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val path = chain.request().url.encodedPath
            paths.add(path)
            val body = when (path) {
                "/api/staff/event" -> eventJson
                "/api/staff/event/check-in-progress" -> """{"validTickets":10,"checkedInTickets":3,"remainingTickets":7,"percentage":30}"""
                else -> error("Staff must not call $path")
            }
            Response.Builder().request(chain.request()).code(200).protocol(Protocol.HTTP_1_1)
                .message("OK").body(body.toResponseBody()).build()
        }.build()

        val session = Session(Profile(5, "An", "STAFF"), Role.STAFF, Api(transport = client))
        compose.setContent { MaterialTheme(colorScheme = palette, typography = ticketTypography) { Workspace(session) {} } }

        waitFor("Chọn suất diễn")
        compose.onNodeWithText("Thông tin nhận tiền").assertDoesNotExist()
        Assert.assertTrue(paths.none { it.contains("payment-info") })
    }
}
