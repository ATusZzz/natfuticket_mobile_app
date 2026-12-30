package vn.natfuticket.gate

import org.junit.Assert.*
import org.junit.Test
import vn.natfuticket.gate.core.ApiFailure
import vn.natfuticket.gate.feature.checkin.*

class ScanGuardTest {
    @Test fun ignoresRepeatedFramesAndConcurrentRequests() {
        val guard = ScanGuard()
        assertFalse(guard.take(" "))
        assertTrue(guard.take("A"))
        assertFalse(guard.take("B"))
        guard.next()
        assertFalse(guard.take(" A "))
        assertTrue(guard.take("B"))
        guard.reset()
        assertTrue(guard.take("B"))
    }

    @Test fun distinguishConflictsFromUncertainResults() {
        assertEquals(GateOutcome.USED, GateOutcome.failure(ApiFailure(409, "Vé này đã được check-in trước đó.")))
        assertEquals(GateOutcome.REJECTED, GateOutcome.failure(ApiFailure(409, "Sai suất")))
        for (status in listOf(0, 408, 503)) assertEquals(GateOutcome.UNCERTAIN, GateOutcome.failure(ApiFailure(status, "")))
    }
}
