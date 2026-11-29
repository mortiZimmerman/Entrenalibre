package org.entrenalibre.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test fun parsesTemplateFieldsForWorkoutAndExercise() {
        val rows = CsvPlans.parse(CsvPlans.template())
        assertEquals(2, rows.size)
        assertEquals("Fuerza inicial", rows.first().workout)
        assertEquals("Lunes", rows.first().day)
        assertEquals("Fuerza", rows.first().type)
        assertEquals(120, rows.last().durationSeconds)
        assertEquals("Cardio", rows.last().type)
        assertEquals(0.5, rows.last().distanceKm!!, 0.0)
    }

    @Test fun exportedCsvRoundTripsQuotedFieldsAndValues() {
        val workout = org.entrenalibre.app.data.Workout(id = 4, name = "Plan, tarde", category = "Fuerza", day = "Miércoles")
        val exercise = org.entrenalibre.app.data.Exercise(workoutId = 4, name = "Press \"suave\"", sets = 4, reps = "6, 8", weightKg = 22.5, exerciseType = "Fuerza", distanceKm = 2.5, restSeconds = 90, notes = "control, sin prisa")
        val exported = CsvPlans.export(listOf(workout), listOf(exercise))
        assertTrue(exported.startsWith("\uFEFF"))
        val imported = CsvPlans.parse(exported).single()
        assertEquals(workout.name, imported.plan)
        assertEquals(exercise.name, imported.exercise)
        assertEquals(exercise.reps, imported.reps)
        assertEquals(exercise.weightKg!!, imported.weight!!, 0.0)
        assertEquals(exercise.exerciseType, imported.type)
        assertEquals(exercise.distanceKm!!, imported.distanceKm!!, 0.0)
        assertEquals(exercise.notes, imported.notes)
    }
}
