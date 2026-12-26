package br.com.nossacasa

/**
 * Tracks optimistic local writes while their server sync is in flight.
 * Entries expire automatically so interrupted requests cannot block an item forever.
 */
internal object PendingSyncGuard {
    private const val EXPIRY_MS = 5 * 60 * 1000L
    private val pending = mutableMapOf<String, Long>()

    @Synchronized
    fun begin(id: String) {
        val now = System.currentTimeMillis()
        pending.entries.removeAll { now - it.value > EXPIRY_MS }
        pending[id] = now
    }

    @Synchronized
    fun finish(id: String) {
        pending.remove(id)
    }

    @Synchronized
    fun isPending(id: String): Boolean {
        val startedAt = pending[id] ?: return false
        if (System.currentTimeMillis() - startedAt > EXPIRY_MS) {
            pending.remove(id)
            return false
        }
        return true
    }
}
