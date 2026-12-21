package com.familiasegura.data.repo

import com.familiasegura.data.local.db.FamiliaSeguraDb

data class OutboxItem(
    val id: Long,
    val endpoint: String,
    val payloadJson: String,
    val createdAtEpochSec: Long,
    val retryCount: Long,
)

interface OutboxStore {
    fun enqueue(endpoint: String, payloadJson: String, nowEpochSec: Long)
    fun listPending(): List<OutboxItem>
    fun delete(id: Long)
    fun incrementRetry(id: Long)
    fun clearAll()
}

interface OutboxSender {
    suspend fun send(endpoint: String, payloadJson: String): Boolean
}

class SqlDelightOutboxStore(
    private val db: FamiliaSeguraDb,
) : OutboxStore {
    private val queries = db.familiaSeguraQueries

    override fun enqueue(endpoint: String, payloadJson: String, nowEpochSec: Long) {
        queries.enqueueOutbox(endpoint, payloadJson, nowEpochSec)
    }

    override fun listPending(): List<OutboxItem> {
        return queries.selectPendingOutbox().executeAsList().map { row ->
            OutboxItem(
                id = row.id,
                endpoint = row.endpoint,
                payloadJson = row.payload_json,
                createdAtEpochSec = row.created_at_epoch_sec,
                retryCount = row.retry_count,
            )
        }
    }

    override fun delete(id: Long) {
        queries.deleteOutboxById(id)
    }

    override fun incrementRetry(id: Long) {
        queries.incrementOutboxRetry(id)
    }

    override fun clearAll() {
        queries.clearOutbox()
    }
}

/**
 * Procesa la cola offline en orden FIFO. Descarta pings de heartbeat viejos tras 5 fallos,
 * pero conserva siempre eventos críticos de llegada y SOS.
 */
class OfflineOutboxProcessor(
    private val store: OutboxStore,
    private val sender: OutboxSender,
    private val maxHeartbeatRetries: Long = 5L,
) {
    fun enqueue(endpoint: String, payloadJson: String, nowEpochSec: Long) {
        store.enqueue(endpoint, payloadJson, nowEpochSec)
    }

    fun pendingCount(): Int = store.listPending().size

    fun clearAll() {
        store.clearAll()
    }

    suspend fun flushPending(): Int {
        var sentCount = 0
        val pending = store.listPending()
        for (item in pending) {
            val ok = runCatching { sender.send(item.endpoint, item.payloadJson) }.getOrDefault(false)
            if (ok) {
                store.delete(item.id)
                sentCount++
            } else {
                val isHeartbeat = item.endpoint.contains("/heartbeat")
                if (isHeartbeat && item.retryCount + 1L >= maxHeartbeatRetries) {
                    store.delete(item.id)
                } else {
                    store.incrementRetry(item.id)
                }
            }
        }
        return sentCount
    }
}
