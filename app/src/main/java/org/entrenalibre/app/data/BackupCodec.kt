package org.entrenalibre.app.data

import org.json.JSONArray
import org.json.JSONObject

object BackupCodec {
    suspend fun encode(dao: TrainingDao): JSONObject {
        fun Workout.json() = JSONObject().put("id", id).put("name", name).put("category", category).put("day", day).put("notes", notes).put("createdAt", createdAt)
        val plans = dao.allWorkouts()
        return JSONObject().put("format", "entrenalibre-backup").put("version", 1)
            .put("workouts", JSONArray(plans.map { it.json() }))
            .put("exercises", JSONArray(dao.allExercises().map { JSONObject().put("id", it.id).put("workoutId", it.workoutId).put("name", it.name).put("sets", it.sets).put("reps", it.reps).put("weightKg", it.weightKg ?: JSONObject.NULL).put("durationSeconds", it.durationSeconds ?: JSONObject.NULL).put("restSeconds", it.restSeconds).put("notes", it.notes) }))
            .put("sessions", JSONArray(dao.allSessions().map { JSONObject().put("workoutName", it.workoutName).put("startedAt", it.startedAt).put("durationSeconds", it.durationSeconds).put("setsCompleted", it.setsCompleted).put("notes", it.notes) }))
            .put("weights", JSONArray(dao.allWeights().map { JSONObject().put("kilograms", it.kilograms).put("recordedAt", it.recordedAt).put("notes", it.notes) }))
            .put("foods", JSONArray(dao.allFoods().map { JSONObject().put("name", it.name).put("meal", it.meal).put("recordedAt", it.recordedAt).put("notes", it.notes) }))
            .put("goals", JSONArray(dao.allGoals().map { JSONObject().put("name", it.name).put("target", it.target).put("createdAt", it.createdAt).put("active", it.active) }))
    }

    fun decode(source: String): JSONObject {
        val data = JSONObject(source)
        require(data.optString("format") == "entrenalibre-backup" && data.optInt("version") == 1) { "Formato o versión de copia desconocidos" }
        val plans = data.optJSONArray("workouts") ?: error("Falta la lista de entrenamientos")
        val exercises = data.optJSONArray("exercises") ?: JSONArray()
        require(plans.length() <= 10000 && exercises.length() <= 100000) { "La copia supera el tamaño máximo admitido" }
        for (i in 0 until plans.length()) require(plans.getJSONObject(i).optString("name").isNotBlank()) { "Entrenamiento ${i + 1} sin nombre" }
        for (i in 0 until exercises.length()) require(exercises.getJSONObject(i).optString("name").isNotBlank()) { "Ejercicio ${i + 1} sin nombre" }
        return data
    }

    suspend fun restore(data: JSONObject, dao: TrainingDao) {
        val idMap = mutableMapOf<Long, Long>()
        val plans = data.getJSONArray("workouts")
        for (i in 0 until plans.length()) {
            val row = plans.getJSONObject(i)
            idMap[row.optLong("id", i.toLong())] = dao.addWorkout(Workout(name = row.getString("name"), category = row.optString("category", "Personalizado"), day = row.optString("day", "Sin día"), notes = row.optString("notes"), createdAt = row.optLong("createdAt", System.currentTimeMillis())))
        }
        val exercises = data.optJSONArray("exercises") ?: JSONArray()
        for (i in 0 until exercises.length()) {
            val row = exercises.getJSONObject(i); val parent = idMap[row.optLong("workoutId")] ?: continue
            dao.addExercise(Exercise(workoutId = parent, name = row.getString("name"), sets = row.optInt("sets", 3), reps = row.optString("reps", ""), weightKg = if (row.isNull("weightKg")) null else row.optDouble("weightKg"), durationSeconds = if (row.isNull("durationSeconds")) null else row.optInt("durationSeconds"), restSeconds = row.optInt("restSeconds", 60), notes = row.optString("notes")))
        }
        val sessions = data.optJSONArray("sessions") ?: JSONArray()
        for (i in 0 until sessions.length()) { val row = sessions.getJSONObject(i); dao.addSession(WorkoutSession(workoutName = row.optString("workoutName", "Sesión"), startedAt = row.optLong("startedAt", System.currentTimeMillis()), durationSeconds = row.optInt("durationSeconds"), setsCompleted = row.optInt("setsCompleted"), notes = row.optString("notes"))) }
        val weights = data.optJSONArray("weights") ?: JSONArray()
        for (i in 0 until weights.length()) { val row = weights.getJSONObject(i); dao.addWeight(WeightEntry(kilograms = row.getDouble("kilograms"), recordedAt = row.optLong("recordedAt", System.currentTimeMillis()), notes = row.optString("notes"))) }
        val foods = data.optJSONArray("foods") ?: JSONArray()
        for (i in 0 until foods.length()) { val row = foods.getJSONObject(i); dao.addFood(FoodEntry(name = row.getString("name"), meal = row.optString("meal", "Comida"), recordedAt = row.optLong("recordedAt", System.currentTimeMillis()), notes = row.optString("notes"))) }
        val goals = data.optJSONArray("goals") ?: JSONArray()
        for (i in 0 until goals.length()) { val row = goals.getJSONObject(i); dao.addGoal(Goal(name = row.getString("name"), target = row.optString("target"), createdAt = row.optLong("createdAt", System.currentTimeMillis()), active = row.optBoolean("active", true))) }
    }
}
