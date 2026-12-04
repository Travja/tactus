package com.travja.tactus.flash

import com.travja.tactus.flash.TorchTiming.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class TorchTimingTest {
    private val ms = 1_000_000L
    private val longAgo = -10_000 * ms

    @Test fun `fires the latency early`() {
        // Heard at 1000 ms; with 50 ms latency it fires at 950 ms.
        assertEquals(Action.Wait(20 * ms), TorchTiming.decide(900 * ms, 1000 * ms, 500 * ms, 0, longAgo))
        assertEquals(Action.Wait(5 * ms), TorchTiming.decide(945 * ms, 1000 * ms, 500 * ms, 0, longAgo))
        assertEquals(Action.Fire(70 * ms), TorchTiming.decide(949 * ms, 1000 * ms, 500 * ms, 0, longAgo))
    }

    @Test fun `offset moves the flash`() {
        // +30 ms later: fires at 980 ms.
        assertEquals(Action.Wait(20 * ms), TorchTiming.decide(955 * ms, 1000 * ms, 500 * ms, 30, longAgo))
        assertEquals(Action.Fire(70 * ms), TorchTiming.decide(979 * ms, 1000 * ms, 500 * ms, 30, longAgo))
    }

    @Test fun `short pulses get short flashes, late or crowded flashes are skipped`() {
        assertEquals(Action.Fire(45 * ms), TorchTiming.decide(950 * ms, 1000 * ms, 100 * ms, 0, longAgo))
        assertEquals(Action.Skip, TorchTiming.decide(1000 * ms, 1000 * ms, 500 * ms, 0, longAgo))
        assertEquals(Action.Skip, TorchTiming.decide(950 * ms, 1000 * ms, 500 * ms, 0, lastOffNanos = 920 * ms))
    }
}
