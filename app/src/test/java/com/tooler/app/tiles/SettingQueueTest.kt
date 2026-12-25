package com.tooler.app.tiles

import org.junit.Assert.*
import org.junit.Test

class SettingQueueTest {
    @Test fun doubleTapAdvancesFromPreviewWhileFirstWriteRuns() {
        val queue = SettingQueue<Int>()
        assertTrue(queue.offer(1))
        assertFalse(queue.offer(0))
        assertEquals(0, queue.finish(1))
        assertEquals(0, queue.desired)
        assertNull(queue.finish(0))
        assertTrue(queue.offer(2))
    }

    @Test fun intermediateTargetIsSkippedAndLaterClicksStillWork() {
        val queue = SettingQueue<Int>()
        assertTrue(queue.offer(1))
        assertFalse(queue.offer(0))
        assertFalse(queue.offer(2))
        assertEquals(2, queue.finish(1))
        assertFalse(queue.offer(1))
        assertEquals(1, queue.finish(2))
        assertNull(queue.finish(1))
        assertNull(queue.desired)
    }

    @Test fun returningToInFlightTargetRequiresNoDuplicateWrite() {
        val queue = SettingQueue<Boolean>()
        assertTrue(queue.offer(true))
        assertFalse(queue.offer(false))
        assertFalse(queue.offer(true))
        assertNull(queue.finish(true))
        assertTrue(queue.offer(false))
    }

    @Test fun dnsRequiresSavedHostnameOnlyWhenEnteringCustomMode() {
        assertEquals(PrivateDnsMode.AUTO, nextPrivateDnsMode(PrivateDnsMode.OFF, null))
        assertNull(nextPrivateDnsMode(PrivateDnsMode.AUTO, null))
        assertEquals(PrivateDnsMode.HOSTNAME, nextPrivateDnsMode(PrivateDnsMode.AUTO, "dns.example"))
        assertEquals(PrivateDnsMode.AUTO, nextPrivateDnsMode(PrivateDnsMode.HOSTNAME, "dns.example"))
    }
}