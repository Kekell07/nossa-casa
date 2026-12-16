package br.com.nossacasa

import org.junit.Assert.assertEquals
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
}
