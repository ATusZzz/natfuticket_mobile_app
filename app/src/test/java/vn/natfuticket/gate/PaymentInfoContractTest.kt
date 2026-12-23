package vn.natfuticket.gate

import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.*
import org.junit.Assert.*
import vn.natfuticket.gate.core.*
import vn.natfuticket.gate.feature.auth.*
import vn.natfuticket.gate.feature.events.*
import java.math.BigDecimal

class PaymentInfoContractTest {
    private val server = MockWebServer()
    private lateinit var api: Api
    private lateinit var organizer: Session
    private lateinit var staff: Session

    @Before fun setup() {
        server.start()
        api = Api(server.url("/").toString())
        organizer = Session(Profile(2, "Minh", "ORGANIZER"), Role.ORGANIZER, api)
        staff = Session(Profile(5, "An", "STAFF"), Role.STAFF, api)
    }

    @After fun stop() {
        api.close()
        server.shutdown()
    }

    private fun csrf() {
        server.enqueue(MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=xsrf-pay; Path=/"))
    }

    @Test fun organizerReadsAllPayoutStatesMatchingBackendContract() = runBlocking {
        val repo = EventRepository(organizer)
        val cases = listOf(
            null to "Chưa lập phiếu",
            "PENDING" to "Chờ thanh toán",
            "PROCESSING" to "Đang xử lý",
            "COMPLETED" to "Đã thanh toán",
            "REJECTED" to "Cần kiểm tra lại"
        )
        for ((status, expectedLabel) in cases) {
            val payoutJson = if (status == null) "null" else """
                {"payoutCode":"NATFUP21","status":"$status","netAmount":95000000,"transferredAt":${if (status == "COMPLETED") "\"2026-12-23T03:00:00Z\"" else "null"}}
            """.trimIndent()
            val editable = status == null || status == "REJECTED"
            server.enqueue(MockResponse().setBody("""
                {
                  "eventId": 21,
                  "eventStatus": "COMPLETED",
                  "endedAt": "2026-12-20T15:00:00Z",
                  "eligiblePayoutAt": "2026-12-22T15:00:00Z",
                  "paymentInfo": {
                    "bankName": "Vietcombank",
                    "accountHolderName": "NGUYỄN VĂN A",
                    "accountNumber": "001234567890",
                    "updatedAt": "2026-12-21T10:00:00Z"
                  },
                  "payout": $payoutJson,
                  "editable": $editable
                }
            """.trimIndent()))

            val res = repo.paymentInfo(21)
            assertEquals(21L, res.eventId)
            assertEquals("COMPLETED", res.eventStatus)
            assertEquals("001234567890", res.paymentInfo?.accountNumber)
            assertEquals(editable, res.editable)
            assertEquals(expectedLabel, payoutStatusLabel(res.payout?.status))
            if (status != null) {
                assertEquals("NATFUP21", res.payout?.payoutCode)
                assertEquals(BigDecimal("95000000"), res.payout?.netAmount)
            }
            val req = server.takeRequest()
            assertEquals("GET", req.method)
            assertEquals("/api/organizer/events/21/payment-info", req.path)
        }
    }

    @Test fun organizerSavesBankInfoWithCsrfLeadingZerosAndVietnameseAccents() = runBlocking {
        val repo = EventRepository(organizer)
        csrf()
        server.enqueue(MockResponse().setBody("""
            {
              "eventId": 21,
              "eventStatus": "COMPLETED",
              "endedAt": "2026-12-20T15:00:00Z",
              "eligiblePayoutAt": "2026-12-22T15:00:00Z",
              "paymentInfo": {
                "bankName": "Ngân hàng TMCP Ngoại thương Việt Nam",
                "accountHolderName": "NGUYỄN VĂN Á",
                "accountNumber": "0001234567890",
                "updatedAt": "2026-12-21T10:05:00Z"
              },
              "payout": null,
              "editable": true
            }
        """.trimIndent()))

        val form = PaymentInfoForm(
            "  Ngân hàng TMCP Ngoại thương Việt Nam  ",
            "  NGUYỄN VĂN Á  ",
            " 0001234567890 "
        )
        assertNull(form.validate())
        assertFalse(form.toString().contains("0001234567890"))

        val updated = repo.savePaymentInfo(21, form)
        assertEquals("0001234567890", updated.paymentInfo?.accountNumber)
        assertFalse(updated.paymentInfo.toString().contains("0001234567890"))

        assertEquals("/api/auth/csrf", server.takeRequest().path)
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertEquals("/api/organizer/events/21/payment-info", put.path)
        assertEquals("xsrf-pay", put.getHeader("X-XSRF-TOKEN"))
        val json = JsonParser.parseString(put.body.readUtf8()).asJsonObject
        assertEquals(setOf("bankName", "accountHolderName", "accountNumber"), json.keySet())
        assertEquals("Ngân hàng TMCP Ngoại thương Việt Nam", json["bankName"].asString)
        assertEquals("NGUYỄN VĂN Á", json["accountHolderName"].asString)
        assertEquals("0001234567890", json["accountNumber"].asString)
    }

    @Test fun staffCannotCallPaymentInfoEndpoints() = runBlocking {
        val repo = EventRepository(staff)
        assertTrue(runCatching { repo.paymentInfo(21) }.exceptionOrNull() is IllegalStateException)
        assertTrue(
            runCatching { repo.savePaymentInfo(21, PaymentInfoForm("VCB", "BTC", "00123456")) }.exceptionOrNull()
                is IllegalStateException
        )
        assertEquals(0, server.requestCount)
    }

    @Test fun validationRejectsInvalidAccountNumbersAndPreservesLeadingZeros() {
        assertNull(PaymentInfoForm("Vietcombank", "NGUYỄN VĂN A", "001234567890").validate())
        assertNotNull(PaymentInfoForm("  ", "NGUYỄN VĂN A", "001234567890").validate())
        assertNotNull(PaymentInfoForm("A".repeat(151), "NGUYỄN VĂN A", "001234567890").validate())
        assertNotNull(PaymentInfoForm("VCB", "   ", "001234567890").validate())
        assertNotNull(PaymentInfoForm("VCB", "A".repeat(151), "001234567890").validate())
        for (bad in listOf("", "   ", "123ABC456", "123-456-789", "123.456.789", "-123456", "1e10", "1".repeat(51))) {
            assertNotNull("Expected invalid for $bad", PaymentInfoForm("VCB", "NGUYEN VAN A", bad).validate())
        }
        assertEquals("••••••••7890", maskAccountNumber("001234567890"))
        assertEquals("••••", maskAccountNumber("1234"))
    }

    @Test fun conflict409IsSurfacedToOrganizer() = runBlocking {
        val repo = EventRepository(organizer)
        csrf()
        server.enqueue(
            MockResponse()
                .setResponseCode(409)
                .setBody("""{"message":"Thông tin nhận tiền đã được khóa do phiếu thanh toán đã được lập."}""")
        )
        val ex = runCatching {
            repo.savePaymentInfo(21, PaymentInfoForm("VCB", "NGUYEN VAN A", "001234567890"))
        }.exceptionOrNull() as ApiFailure
        assertEquals(409, ex.status)
        assertTrue(ex.message!!.contains("đã được khóa"))
    }

    @Test fun eventFlagsControlCancelAndPaymentInfoVisibility() {
        val active = Event(1, "Active", "PUBLISHED", null, null, null, null, 1, 10, 5, null, null,
            canCancel = true, canAccessPaymentInfo = false, hasPaymentInfo = false)
        assertTrue(active.allowCancel)
        assertFalse(active.allowPaymentInfo)
        assertFalse(active.missingPaymentInfo)

        val endedMissing = Event(2, "Ended", "COMPLETED", null, null, null, null, 1, 10, 5, null, null,
            canCancel = false, canAccessPaymentInfo = true, hasPaymentInfo = false)
        assertFalse(endedMissing.allowCancel)
        assertTrue(endedMissing.allowPaymentInfo)
        assertTrue(endedMissing.missingPaymentInfo)
        assertFalse(endedMissing.copy(canAccessPaymentInfo = null).allowPaymentInfo)
        assertFalse(endedMissing.copy(canAccessPaymentInfo = false).allowPaymentInfo)
        assertFalse(endedMissing.copy(payoutStatus = "PROCESSING").missingPaymentInfo)
        assertTrue(endedMissing.copy(payoutStatus = "REJECTED").missingPaymentInfo)

        val cancelled = Event(3, "Cancelled", "CANCELLED", null, null, null, null, 1, 10, 0, null, null,
            canCancel = false, canAccessPaymentInfo = false, hasPaymentInfo = false)
        assertFalse(cancelled.allowCancel)
        assertFalse(cancelled.allowPaymentInfo)
        assertFalse(cancelled.missingPaymentInfo)
    }
}
