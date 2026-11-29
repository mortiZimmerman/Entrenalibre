package org.entrenalibre.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.entrenalibre.app.data.AppDatabase
import org.entrenalibre.app.data.Exercise
import org.entrenalibre.app.data.Workout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DatabasePersistenceTest {
    @Test fun workoutsAndExercisesSurviveDatabaseCloseAndReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "persistence-${UUID.randomUUID()}.db"
        context.deleteDatabase(databaseName)
        val firstOpen = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).build()
        val workoutId = firstOpen.trainingDao().addWorkout(Workout(name = "Persistencia local", day = "Lunes"))
        firstOpen.trainingDao().addExercise(Exercise(workoutId = workoutId, name = "Marcha", exerciseType = "Cardio", durationSeconds = 120, distanceKm = 0.5))
        firstOpen.close()

        val reopened = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).build()
        try {
            val workout = reopened.trainingDao().allWorkouts().single()
            val exercise = reopened.trainingDao().allExercises().single()
            assertEquals("Persistencia local", workout.name)
            assertEquals(workout.id, exercise.workoutId)
            assertEquals("Cardio", exercise.exerciseType)
            assertEquals(0.5, exercise.distanceKm!!, 0.0)
            assertEquals(120, exercise.durationSeconds)
        } finally {
            reopened.close()
            context.deleteDatabase(databaseName)
        }
    }
}
