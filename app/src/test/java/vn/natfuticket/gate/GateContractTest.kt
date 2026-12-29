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
import vn.natfuticket.gate.feature.checkin.*

class GateContractTest {
    private val server = MockWebServer()
    private lateinit var api: Api
    private lateinit var staff: Session
    private val start = java.time.Instant.now()
    private val show = Show(17, "Đêm một", start.toString(), null, null, "SCHEDULED", null, start.plusSeconds(3600).toString())
    private val second = show.copy(showId = 18, showName = "Đêm hai")
    private val event = Event(8, "NATFU", "PUBLISHED", null, null, null, null, 2, 0, 0, null, listOf(show, second))

    @Before fun setup() {
        server.start()
        api = Api(server.url("/").toString())
        staff = Session(Profile(5, "An", "STAFF"), Role.STAFF, api)
    }
    @After fun stop() { api.close(); server.shutdown() }
    private fun json(value: String) { server.enqueue(MockResponse().setBody(value)) }
    private fun csrf() {
        server.enqueue(MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=test; Path=/"))
    }
    private fun auth(role: String) {
        csrf()
        server.enqueue(MockResponse().setBody("{}").addHeader("Set-Cookie","access_token=demo; Path=/; HttpOnly"))
        json("""{"accountId":5,"fullName":"An","role":"$role"}""")
    }

    @Test fun staffLoginSendsCsrfAndUsesOnlyAssignedSchedule() = runBlocking {
        auth("STAFF")
        val session = AuthRepository(api).login(" staff@example.test ", "test")
        assertEquals(Role.STAFF, session.role)
        json(api.gson.toJson(event))
        assertEquals(2, EventRepository(session).events().single().shows?.size)
        assertEquals("/api/auth/csrf", server.takeRequest().path)
        val login = server.takeRequest()
        assertEquals("test", login.getHeader("X-XSRF-TOKEN"))
        assertTrue(server.takeRequest().getHeader("Cookie")!!.contains("access_token=demo"))
        assertEquals("/api/staff/event", server.takeRequest().path)
    }

    @Test fun otherRolesAreLoggedOutAndReceiveDedicatedMessage() = runBlocking {
        for (role in listOf("ADMIN","CUSTOMER")) {
            auth(role)
            csrf()
            json("{}")
            val ex = runCatching { AuthRepository(api).login("gate@example.test", "test") }.exceptionOrNull()
            assertTrue(ex is ApiFailure && ex.message!!.contains("chỉ dành cho"))
            repeat(4) { server.takeRequest() }
            assertEquals("/api/auth/logout", server.takeRequest().path)
        }
    }

    @Test fun unverifiedAccountCannotOpenWorkspace() = runBlocking {
        csrf()
        server.enqueue(MockResponse().setResponseCode(202).setBody("{}"))
        val ex = runCatching { AuthRepository(api).login("gate@example.test", "test") }.exceptionOrNull()
        assertEquals(202, (ex as ApiFailure).status)
        assertEquals(2, server.requestCount)
    }

    @Test fun passwordRecoveryUsesSeparateCsrfAndPreservesOtpZeros() = runBlocking {
        val recovery = PasswordRecovery(api)
        csrf()
        json("""{"email":"staff@example.test","expiresAt":"2099-01-01T00:05:00Z","resendAt":"2099-01-01T00:01:00Z"}""")
        val pending = recovery.requestCode(" Staff@example.test ")
        assertEquals("/api/auth/csrf", server.takeRequest().path)
        val request = server.takeRequest()
        assertEquals("/api/auth/forgot-password", request.path)
        assertEquals("test", request.getHeader("X-XSRF-TOKEN"))
        assertEquals("""{"email":"staff@example.test"}""", request.body.readUtf8())
        csrf()
        json("""{"message":"Đã đặt lại mật khẩu."}""")
        assertEquals("Đã đặt lại mật khẩu.", recovery.reset(pending, "001234", "Test1234", "Test1234"))
        assertEquals("/api/auth/csrf", server.takeRequest().path)
        val reset = server.takeRequest()
        assertEquals("/api/auth/reset-password", reset.path)
        assertEquals("test", reset.getHeader("X-XSRF-TOKEN"))
        val data = JsonParser.parseString(reset.body.readUtf8()).asJsonObject
        assertEquals("001234", data["otp"].asString)
        assertEquals(pending.email, data["email"].asString)
        assertEquals("Test1234", data["password"].asString)
        assertEquals(data["password"], data["confirmation"])
    }

    @Test fun invalidRecoveryDoesNotReachServer() = runBlocking {
        val recovery = PasswordRecovery(api)
        val pending = PendingReset("test@example.test", java.time.Instant.MAX, java.time.Instant.EPOCH)
        val expired = pending.copy(expiresAt = java.time.Instant.EPOCH)
        val long = "Test1" + "ế".repeat(24)
        assertTrue(runCatching { recovery.requestCode("abc") }.exceptionOrNull() is ApiFailure)
        for ((otp, pwd, confirm) in listOf(
            Triple("12345", "Test1234", "Test1234"), Triple("123456", "test1234", "test1234"),
            Triple("123456", "Test1234", "Test1235"), Triple("123456", long, long)
        )) assertTrue(runCatching { recovery.reset(pending, otp, pwd, confirm) }.exceptionOrNull() is ApiFailure)
        assertTrue(runCatching { recovery.reset(expired, "123456", "Test1234", "Test1234") }.exceptionOrNull() is ApiFailure)
        assertEquals(0, server.requestCount)
    }

    @Test fun recoveryRejectsMismatchedAddressAndSurfacesServerErrors() = runBlocking {
        val recovery = PasswordRecovery(api)
        csrf()
        json("""{"email":"another@example.test","expiresAt":"2099-01-01T00:05:00Z","resendAt":"2099-01-01T00:01:00Z"}""")
        assertTrue(runCatching { recovery.requestCode("staff@example.test") }.isFailure)
        csrf()
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"message":"Tài khoản đã bị khóa."}"""))
        assertEquals("Tài khoản đã bị khóa.", runCatching { recovery.requestCode("staff@example.test") }.exceptionOrNull()?.message)
    }

    @Test fun staffCannotCallManagementOrSubmitWithoutShow() = runBlocking {
        val repo = EventRepository(staff)
        val form = StaffRegistration("Ngọc", "staff@example.test", "0912345678", "Test1234")
        assertTrue(runCatching { repo.createStaff(8, form) }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching { repo.cancel(8, "test") }.isFailure)
        assertTrue(runCatching { repo.orders(8,0,"") }.isFailure)
        assertTrue(runCatching { repo.staff(8) }.isFailure)
        assertTrue(runCatching { GateRepository(staff, event).submit(GateState(null,true,"ABC")) }.isFailure)
        assertEquals(0, server.requestCount)
    }

    @Test fun organizerCreatesStaffOnlyForTheSelectedEvent() = runBlocking {
        val organizer = Session(Profile(1, "Minh", "ORGANIZER"), Role.ORGANIZER, api)
        val form = StaffRegistration("  An Nguyễn ", " STAFF@Example.test ", "+84 912-345-678", "Test1234")
        assertNull(form.error("Test1234"))
        csrf()
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"accountId":42,"fullName":"An Nguyễn"}"""))
        EventRepository(organizer).createStaff(8, form)
        assertEquals("/api/auth/csrf", server.takeRequest().path)
        val request = server.takeRequest()
        assertEquals("/api/organizer/events/8/staff", request.path)
        assertEquals("POST", request.method)
        assertEquals("test", request.getHeader("X-XSRF-TOKEN"))
        val data = JsonParser.parseString(request.body.readUtf8()).asJsonObject
        assertEquals(setOf("email","fullName","phone","password"), data.keySet())
        assertEquals("An Nguyễn", data["fullName"].asString)
        assertEquals("staff@example.test", data["email"].asString)
        assertEquals("0912345678", data["phone"].asString)
        assertEquals("Test1234", data["password"].asString)
    }

    @Test fun staffRegistrationRejectsInvalidFields() {
        fun form(name: String = "Ngọc", email: String = "staff@example.test",
                 phone: String = "0912345678", password: String = "Test1234") =
            StaffRegistration(name, email, phone, password)
        assertNotNull(form(name = " ").error("Test1234"))
        assertNotNull(form(email = "abc").error("Test1234"))
        assertNotNull(form(phone = "0123456789").error("Test1234"))
        assertNotNull(form().error("Test1235"))
        for (bad in listOf("short1", "test1234", "TEST1234", "Test 1234", "Test1" + "ệ".repeat(24))) {
            assertNotNull(form(password = bad).error(bad))
        }
    }

    @Test fun duplicateStaffEmailIsReturnedToOrganizer() = runBlocking {
        val repo = EventRepository(Session(Profile(1, "Minh", "ORGANIZER"), Role.ORGANIZER, api))
        csrf()
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"message":"Email này đã được sử dụng."}"""))
        val failure = runCatching {
            repo.createStaff(8, StaffRegistration("An", "staff@example.test", "0912345678", "Test1234"))
        }.exceptionOrNull() as ApiFailure
        assertEquals(409, failure.status)
        assertEquals("Email này đã được sử dụng.", failure.message)
        assertEquals(2, server.requestCount)
    }

    @Test fun switchingGatesClearsPendingQrAndNeverReassignsATicket() {
        val initial = GateState(show, false, code = "token", qr = true)
        val changed = initial.select(second, Role.STAFF)
        assertEquals("", changed.code)
        assertFalse(changed.qr)
        assertEquals(18L, changed.selected!!.showId)
        assertEquals(17L, initial.selected!!.showId)
        val busy = initial.copy(sending = true)
        assertSame(busy, busy.select(second, Role.STAFF))
        assertEquals(0, server.requestCount)
    }

    @Test fun foreignShowNeverReachesTheGateApi() = runBlocking {
        val incorrect = GateState(show.copy(showId = 99), false, code = "ABC")
        assertTrue(runCatching { GateRepository(staff, event).submit(incorrect) }.isFailure)
        assertEquals(0, server.requestCount)
    }

    @Test fun qrAndManualSendExclusiveReferencesWithEventAndShow() = runBlocking {
        val repo = GateRepository(staff, event)
        for (qr in listOf(false,true)) {
            csrf()
            json("""{"holderName":"An","showName":"Đêm một","ticketTypeName":"VIP","checkInTime":"2026-12-20T12:21:15Z"}""")
            assertEquals("An", repo.submit(GateState(show, false, " ABC ", qr)).holderName)
            server.takeRequest()
            val post = server.takeRequest()
            assertEquals("/api/check-in", post.path)
            val body = JsonParser.parseString(post.body.readUtf8()).asJsonObject
            assertEquals(8L, body["eventId"].asLong)
            assertEquals(17L, body["showId"].asLong)
            assertEquals("ABC", body[if (qr) "qrToken" else "ticketCode"].asString)
            assertEquals(3, body.size())
        }
    }

    @Test fun duplicateCheckinIsNotRetried() = runBlocking {
        csrf()
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"message":"Vé đã dùng"}"""))
        val ex = runCatching { GateRepository(staff,event).submit(GateState(show,false,"ABC")) }.exceptionOrNull()
        assertEquals("Vé đã dùng", ex?.message)
        assertEquals(2, server.requestCount)
    }

    @Test fun progressRespectsRoleAndScope() = runBlocking {
        val repo = GateRepository(staff, event)
        val counts = """{"validTickets":3,"checkedInTickets":2,"remainingTickets":1,"percentage":67}"""
        repeat(3) { json(counts) }
        assertEquals(67, repo.progress(17).percentage)
        assertEquals(1L, repo.progress(null).remainingTickets)
        GateRepository(staff.copy(role = Role.ORGANIZER),event).progress(null)
        assertEquals("/api/staff/event/check-in-progress?showId=17", server.takeRequest().path)
        assertEquals("/api/staff/event/check-in-progress", server.takeRequest().path)
        assertEquals("/api/organizer/events/8/check-in-progress", server.takeRequest().path)
    }

    @Test fun midnightGateOpensIndependentlyOfOtherShows() {
        val midnight = java.time.Instant.parse("2027-01-01T00:00:00+07:00")
        val noon = java.time.Instant.parse("2026-12-31T12:00:00+07:00")
        val slot = show.copy(startTime = midnight.toString(), endTime = midnight.plusSeconds(3600).toString())
        val later = second.copy(startTime = midnight.plusSeconds(86400).toString(),
            endTime = midnight.plusSeconds(90000).toString())
        val schedule = event.copy(shows = listOf(slot, later), canCheckIn = false, nextCheckInChangeAt = noon.toString())
        assertFalse(slot.canScanAt(noon.minusMillis(1)))
        assertTrue(GateState(slot, false).canScan(Role.STAFF, schedule, noon))
        assertFalse(GateState(later, false).canScan(Role.ORGANIZER, schedule, noon))
        assertFalse(schedule.gateOpen(now = midnight.plusSeconds(3600)))
        assertTrue(schedule.gateOpen(now = noon.plusSeconds(86400)))
    }

    @Test fun lastActiveShowClosesAtExactEndWithoutWaitingForStatusChange() {
        val end = java.time.Instant.parse("2026-12-22T13:00:00Z")
        val live = show.copy(startTime = end.minusSeconds(3600).toString(), endTime = end.toString())
        val cancelled = second.copy(status = "CANCELLED", endTime = end.plusSeconds(300).toString())
        assertTrue(event.gateOpen(listOf(live, cancelled), end.minusMillis(1)))
        assertFalse(event.gateOpen(listOf(live, cancelled), end))
        assertFalse(event.copy(status = "COMPLETED").gateOpen())
        assertFalse(event.copy(canCheckIn = false).gateOpen())
        assertFalse(event.copy(canAccessPaymentInfo = true).gateOpen())
        val past = show.copy(endTime = "2020-01-01T00:00:00Z")
        assertFalse(GateState(past, false).canScan(Role.STAFF, event))
        assertFalse(GateState(null, true).canScan(Role.ORGANIZER, event.copy(shows = listOf(past))))
    }

    @Test fun closedAndUnpublishedShowsBlockScanning() {
        assertFalse(GateState(show,false).canScan(Role.STAFF,event.copy(status = "CANCELLED")))
        assertFalse(GateState(show.copy(status="COMPLETED"),false).canScan(Role.STAFF,event))
        assertFalse(GateState(null,true).canScan(Role.STAFF,event))
        assertTrue(GateState(null,true).canScan(Role.ORGANIZER,event))
    }

    @Test fun organizerUsesOwnEventsAndPagedOrders() = runBlocking {
        auth("ORGANIZER")
        val session = AuthRepository(api).login("org@example.test","test")
        val repo = EventRepository(session)
        json(api.gson.toJson(listOf(event)))
        json("""{"page":1,"totalPages":2,"items":[]}""")
        assertEquals(8L,repo.events().single().id)
        assertEquals(1,repo.orders(8,1,"An B").page)
        repeat(3) { server.takeRequest() }
        assertEquals("/api/organizer/events",server.takeRequest().path)
        assertEquals("/api/organizer/events/8/bookings?page=1&keyword=An+B",server.takeRequest().path)
    }

    @Test fun unauthorizedSessionIsCleared() = runBlocking {
        var expired = false
        api.expired = { expired = true }
        server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        assertTrue(runCatching { EventRepository(staff).events() }.isFailure)
        assertTrue(expired)
    }
}
