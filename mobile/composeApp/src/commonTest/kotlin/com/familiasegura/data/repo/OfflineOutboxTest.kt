package com.familiasegura.data.repo

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class FakeOutboxStore : OutboxStore {
    private var nextId = 1L
    private val items = mutableListOf<OutboxItem>()

    override fun enqueue(endpoint: String, payloadJson: String, nowEpochSec: Long) {
        items.add(
            OutboxItem(
                id = nextId++,
                endpoint = endpoint,
                payloadJson = payloadJson,
                createdAtEpochSec = nowEpochSec,
                retryCount = 0L,
            ),
        )
    }

    override fun listPending(): List<OutboxItem> = items.toList()

    override fun delete(id: Long) {
        items.removeAll { it.id == id }
    }

    override fun incrementRetry(id: Long) {
        val idx = items.indexOfFirst { it.id == id }
        if (idx >= 0) {
            val cur = items[idx]
            items[idx] = cur.copy(retryCount = cur.retryCount + 1L)
        }
    }

    override fun clearAll() {
        items.clear()
    }
}

class OfflineOutboxTest {

    @Test
    fun flushSendsFifoAndDiscardsOnlyStaleHeartbeats() = runTest {
        val store = FakeOutboxStore()
        var allowSend = false
        val sentOrder = mutableListOf<String>()

        val processor = OfflineOutboxProcessor(
            store = store,
            sender = object : OutboxSender {
                override suspend fun send(endpoint: String, payloadJson: String): Boolean {
                    if (!allowSend) return false
                    sentOrder.add(endpoint)
                    return true
                }
            },
            maxHeartbeatRetries = 3L,
        )

        processor.enqueue("trips/t1/heartbeat", "{}", 100L)
        processor.enqueue("trips/t1/arrive", "{}", 101L)
        processor.enqueue("sos/trigger", "{}", 102L)

        // 3 intentos fallidos -> descarta heartbeat viejo, mantiene arrive y sos
        repeat(3) {
            assertEquals(0, processor.flushPending())
        }
        val remaining = store.listPending()
        assertEquals(2, remaining.size)
        assertEquals("trips/t1/arrive", remaining[0].endpoint)
        assertEquals("sos/trigger", remaining[1].endpoint)

        // Cuando vuelve la red, envía arrive y sos en orden FIFO
        allowSend = true
        assertEquals(2, processor.flushPending())
        assertEquals(listOf("trips/t1/arrive", "sos/trigger"), sentOrder)
        assertEquals(0, processor.pendingCount())
    }

    @Test
    fun clearAllDiscardsPendingItems() = runTest {
        val store = FakeOutboxStore()
        val processor = OfflineOutboxProcessor(
            store = store,
            sender = object : OutboxSender {
                override suspend fun send(endpoint: String, payloadJson: String): Boolean = false
            },
        )
        processor.enqueue("trips/t1/arrive", "{}", 100L)
        processor.enqueue("sos/trigger", "{}", 101L)
        assertEquals(2, processor.pendingCount())
        processor.clearAll()
        assertEquals(0, processor.pendingCount())
    }
}
