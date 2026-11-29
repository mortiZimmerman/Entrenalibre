package org.entrenalibre.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CsvPlansTest {
    @Test fun parsesUtf8BomAndQuotedCommas() {
        val rows = CsvPlans.parse("\uFEFFplan_name,exercise_name,sets,reps,notes\nPlan A,Press,3,8,\"pausa, suave\"")
        assertEquals(1, rows.size)
        assertEquals("pausa, suave", rows.single().notes)
    }

    @Test fun parsesSemicolonAndEscapedQuotes() {
        val rows = CsvPlans.parse("plan_name;exercise_name;sets;reps;notes\nRutina;Remo;4;10;\"control \"\"total\"\"\"")
        assertEquals("control \"total\"", rows.single().notes)
        assertEquals(4, rows.single().sets)
    }

    @Test fun rejectsMissingRequiredHeaders() {
        assertThrows(IllegalArgumentException::class.java) { CsvPlans.parse("name,sets\nPress,3") }
    }

    @Test fun rejectsUnclosedQuotedCell() {
        assertThrows(IllegalArgumentException::class.java) { CsvPlans.parse("plan_name,exercise_name\nPlan,\"Press") }
    }

    @Test fun rejectsInvalidSetCount() {
        assertThrows(IllegalArgumentException::class.java) { CsvPlans.parse("plan_name,exercise_name,sets\nPlan,Press,0") }
    }
}
