package br.com.nossacasa

/**
 * Tracks optimistic local writes and synchronization attempts.
 * Entries expire automatically so interrupted requests cannot block an item forever.
 */
internal object PendingSyncGuard {
    private const val EXPIRY_MS = 5 * 60 * 1000L
    private val pending = mutableMapOf<String, Long>()
    private val inFlight = mutableSetOf<String>()

    @Synchronized
    fun begin(id: String) {
        val now = System.currentTimeMillis()
        pending.entries.removeAll { now - it.value > EXPIRY_MS }
        pending[id] = now
    }

    @Synchronized
    fun tryBegin(id: String): Boolean {
        val now = System.currentTimeMillis()
        inFlight.removeAll { key -> pending[key]?.let { now - it > EXPIRY_MS } ?: false }
        if (!inFlight.add(id)) return false
        pending[id] = now
        return true
    }

    @Synchronized
    fun finish(id: String) {
        pending.remove(id)
        inFlight.remove(id)
    }

    @Synchronized
    fun isPending(id: String): Boolean {
        val startedAt = pending[id] ?: return false
        if (System.currentTimeMillis() - startedAt > EXPIRY_MS) {
            pending.remove(id)
            inFlight.remove(id)
            return false
        }
        return true
    }

    @Synchronized
    fun isInFlight(id: String): Boolean = id in inFlight
}
