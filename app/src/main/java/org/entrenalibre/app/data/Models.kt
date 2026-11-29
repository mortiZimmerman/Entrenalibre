package org.entrenalibre.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "workouts")
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String = "Fuerza",
    val day: String = "Sin día",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val archived: Boolean = false
)

@Entity(tableName = "exercises", foreignKeys = [ForeignKey(entity = Workout::class, parentColumns = ["id"], childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE)], indices = [Index("workoutId")])
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val name: String,
    val sets: Int = 3,
    val reps: String = "8–12",
    val weightKg: Double? = null,
    val durationSeconds: Int? = null,
    val distanceKm: Double? = null,
    val exerciseType: String = "Fuerza",
    val restSeconds: Int = 60,
    val notes: String = ""
)

@Entity(tableName = "sessions")
data class WorkoutSession(@PrimaryKey(autoGenerate = true) val id: Long = 0, val workoutName: String, val startedAt: Long, val durationSeconds: Int, val setsCompleted: Int = 0, val notes: String = "")

@Entity(tableName = "weight_entries")
data class WeightEntry(@PrimaryKey(autoGenerate = true) val id: Long = 0, val kilograms: Double, val recordedAt: Long = System.currentTimeMillis(), val notes: String = "")

@Entity(tableName = "food_entries")
data class FoodEntry(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val meal: String, val recordedAt: Long = System.currentTimeMillis(), val quantity: String? = null, val calories: Int? = null, val proteinGrams: Double? = null, val carbohydratesGrams: Double? = null, val fatGrams: Double? = null, val notes: String = "")

@Entity(tableName = "goals")
data class Goal(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val target: String, val createdAt: Long = System.currentTimeMillis(), val active: Boolean = true)

data class WorkoutWithExercises(@Embedded val workout: Workout, @Relation(parentColumn = "id", entityColumn = "workoutId") val exercises: List<Exercise>)

@Dao
interface TrainingDao {
    @Query("SELECT * FROM workouts WHERE archived = 0 ORDER BY createdAt DESC") fun workouts(): Flow<List<Workout>>
    @Query("SELECT * FROM workouts WHERE id = :id") suspend fun workout(id: Long): Workout?
    @Query("SELECT * FROM exercises WHERE workoutId = :workoutId ORDER BY id") suspend fun exercises(workoutId: Long): List<Exercise>
    @Query("SELECT * FROM exercises WHERE workoutId = :workoutId ORDER BY id") fun exerciseFlow(workoutId: Long): Flow<List<Exercise>>
    @Query("SELECT * FROM sessions ORDER BY startedAt DESC") fun sessions(): Flow<List<WorkoutSession>>
    @Query("SELECT * FROM weight_entries ORDER BY recordedAt DESC") fun weights(): Flow<List<WeightEntry>>
    @Query("SELECT * FROM food_entries ORDER BY recordedAt DESC") fun foods(): Flow<List<FoodEntry>>
    @Query("SELECT * FROM goals WHERE active = 1 ORDER BY createdAt DESC") fun goals(): Flow<List<Goal>>
    @Query("SELECT * FROM workouts") suspend fun allWorkouts(): List<Workout>
    @Query("SELECT * FROM exercises") suspend fun allExercises(): List<Exercise>
    @Query("SELECT * FROM sessions") suspend fun allSessions(): List<WorkoutSession>
    @Query("SELECT * FROM weight_entries") suspend fun allWeights(): List<WeightEntry>
    @Query("SELECT * FROM food_entries") suspend fun allFoods(): List<FoodEntry>
    @Query("SELECT * FROM goals") suspend fun allGoals(): List<Goal>
    @Insert suspend fun addWorkout(workout: Workout): Long
    @Insert suspend fun addExercise(exercise: Exercise)
    @Insert suspend fun addSession(session: WorkoutSession)
    @Insert suspend fun addWeight(entry: WeightEntry)
    @Insert suspend fun addFood(entry: FoodEntry)
    @Insert suspend fun addGoal(goal: Goal)
    @Update suspend fun updateWorkout(workout: Workout)
    @Delete suspend fun deleteWorkout(workout: Workout)
    @Query("DELETE FROM workouts") suspend fun clearWorkouts()
    @Query("DELETE FROM exercises") suspend fun clearExercises()
    @Query("DELETE FROM sessions") suspend fun clearSessions()
    @Query("DELETE FROM weight_entries") suspend fun clearWeights()
    @Query("DELETE FROM food_entries") suspend fun clearFoods()
    @Query("DELETE FROM goals") suspend fun clearGoals()
}

@Database(entities = [Workout::class, Exercise::class, WorkoutSession::class, WeightEntry::class, FoodEntry::class, Goal::class], version = 3, exportSchema = true)
abstract class AppDatabase : RoomDatabase() { abstract fun trainingDao(): TrainingDao }
