package br.com.nossacasa

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HouseholdLogicTest {
    @Test
    fun completedTaskCountCountsOnlyFinishedTasks() {
        val tasks = listOf(
            HouseTask(1, "Lavar louça", true),
            HouseTask(2, "Varrer sala", false),
            HouseTask(3, "Guardar compras", true)
        )
        assertEquals(2, completedTaskCount(tasks))
    }

    @Test
    fun nextTaskIdStartsAtOneForEmptyList() {
        assertEquals(1, nextTaskId(emptyList()))
    }

    @Test
    fun nextTaskIdUsesHighestExistingIdPlusOne() {
        val tasks = listOf(
            HouseTask(2, "A"),
            HouseTask(9, "B"),
            HouseTask(4, "C")
        )
        assertEquals(10, nextTaskId(tasks))
    }
    @Test
    fun pendingRemoteIdIsStableForSameOwnerAndLocalEntry() {
        val first = stablePendingRemoteId("owner-a", "local-1")
        val repeated = stablePendingRemoteId("owner-a", "local-1")
        val differentEntry = stablePendingRemoteId("owner-a", "local-2")
        val differentOwner = stablePendingRemoteId("owner-b", "local-1")
        assertEquals(first, repeated)
        assertNotEquals(first, differentEntry)
        assertNotEquals(first, differentOwner)
    }

    @Test
    fun pendingSyncGuardAllowsOnlyOneConcurrentSyncPerEntry() {
        val id = "pending-sync-guard-test"
        assertTrue(PendingSyncGuard.tryBegin(id))
        assertFalse(PendingSyncGuard.tryBegin(id))
        PendingSyncGuard.finish(id)
        assertTrue(PendingSyncGuard.tryBegin(id))
        PendingSyncGuard.finish(id)
    }

}
