package org.entrenalibre.app.data

import org.json.JSONArray
import org.json.JSONObject

object BackupCodec {
    suspend fun encode(dao: TrainingDao): JSONObject {
        fun Workout.json() = JSONObject().put("id", id).put("name", name).put("category", category).put("day", day).put("notes", notes).put("createdAt", createdAt)
        val plans = dao.allWorkouts()
        return JSONObject().put("format", "entrenalibre-backup").put("version", 1)
            .put("workouts", JSONArray(plans.map { it.json() }))
            .put("exercises", JSONArray(dao.allExercises().map { JSONObject().put("id", it.id).put("workoutId", it.workoutId).put("name", it.name).put("sets", it.sets).put("reps", it.reps).put("weightKg", it.weightKg ?: JSONObject.NULL).put("durationSeconds", it.durationSeconds ?: JSONObject.NULL).put("distanceKm", it.distanceKm ?: JSONObject.NULL).put("exerciseType", it.exerciseType).put("restSeconds", it.restSeconds).put("notes", it.notes) }))
            .put("sessions", JSONArray(dao.allSessions().map { JSONObject().put("workoutName", it.workoutName).put("startedAt", it.startedAt).put("durationSeconds", it.durationSeconds).put("setsCompleted", it.setsCompleted).put("notes", it.notes) }))
            .put("weights", JSONArray(dao.allWeights().map { JSONObject().put("kilograms", it.kilograms).put("recordedAt", it.recordedAt).put("notes", it.notes) }))
            .put("foods", JSONArray(dao.allFoods().map { JSONObject().put("name", it.name).put("meal", it.meal).put("recordedAt", it.recordedAt).put("quantity", it.quantity ?: JSONObject.NULL).put("calories", it.calories ?: JSONObject.NULL).put("proteinGrams", it.proteinGrams ?: JSONObject.NULL).put("carbohydratesGrams", it.carbohydratesGrams ?: JSONObject.NULL).put("fatGrams", it.fatGrams ?: JSONObject.NULL).put("notes", it.notes) }))
            .put("goals", JSONArray(dao.allGoals().map { JSONObject().put("name", it.name).put("target", it.target).put("createdAt", it.createdAt).put("active", it.active) }))
    }

    fun decode(source: String): JSONObject {
        val data = JSONObject(source)
        require(data.optString("format") == "entrenalibre-backup" && data.optInt("version") == 1) { "Formato o versión de copia desconocidos" }
        val plans = data.optJSONArray("workouts") ?: error("Falta la lista de entrenamientos")
        val exercises = data.optJSONArray("exercises") ?: error("Falta la lista de ejercicios")
        val sessions = data.optJSONArray("sessions") ?: error("Falta la lista de sesiones")
        val weights = data.optJSONArray("weights") ?: error("Falta la lista de pesos")
        val foods = data.optJSONArray("foods") ?: error("Falta la lista de comidas")
        val goals = data.optJSONArray("goals") ?: error("Falta la lista de objetivos")
        require(plans.length() <= 10000 && exercises.length() <= 100000 && sessions.length() <= 100000 && weights.length() <= 100000 && foods.length() <= 100000 && goals.length() <= 10000) { "La copia supera el tamaño máximo admitido" }
        val planIds = mutableSetOf<Long>()
        for (i in 0 until plans.length()) { val row = plans.getJSONObject(i); require(row.optString("name").isNotBlank()) { "Entrenamiento ${i + 1} sin nombre" }; require(planIds.add(row.optLong("id", i.toLong()))) { "Identificadores de entrenamiento duplicados" } }
        fun optionalPositive(row: JSONObject, field: String): Double? {
            if (!row.has(field) || row.isNull(field)) return null
            val value = row.optDouble(field, Double.NaN)
            require(value.isFinite() && value > 0) { "$field debe ser un número mayor que cero" }
            return value
        }
        fun optionalNonNegative(row: JSONObject, field: String): Double? {
            if (!row.has(field) || row.isNull(field)) return null
            val value = row.optDouble(field, Double.NaN)
            require(value.isFinite() && value >= 0) { "$field no puede ser negativo" }
            return value
        }
        for (i in 0 until exercises.length()) {
            val row = exercises.getJSONObject(i); require(row.optString("name").isNotBlank()) { "Ejercicio ${i + 1} sin nombre" }
            require(planIds.contains(row.optLong("workoutId", Long.MIN_VALUE))) { "Ejercicio ${i + 1} sin entrenamiento válido" }
            require(row.optInt("sets", 3) in 1..100) { "Ejercicio ${i + 1}: series fuera de rango" }
            require(row.optInt("restSeconds", 60) in 0..3600) { "Ejercicio ${i + 1}: descanso fuera de rango" }
            require(row.optInt("durationSeconds", 1) in 1..604800 || row.isNull("durationSeconds")) { "Ejercicio ${i + 1}: duración fuera de rango" }
            optionalPositive(row, "weightKg"); optionalPositive(row, "distanceKm")
        }
        for (i in 0 until weights.length()) require(optionalPositive(weights.getJSONObject(i), "kilograms") != null) { "Registro de peso ${i + 1} no válido" }
        for (i in 0 until foods.length()) { val row = foods.getJSONObject(i); require(row.optString("name").isNotBlank()) { "Comida ${i + 1} sin nombre" }; val calories = row.optInt("calories", 0); require(row.isNull("calories") || calories >= 0) { "Calorías ${i + 1} no válidas" }; optionalNonNegative(row, "proteinGrams"); optionalNonNegative(row, "carbohydratesGrams"); optionalNonNegative(row, "fatGrams") }
        for (i in 0 until goals.length()) require(goals.getJSONObject(i).optString("name").isNotBlank()) { "Objetivo ${i + 1} sin nombre" }
        for (i in 0 until sessions.length()) require(sessions.getJSONObject(i).optInt("durationSeconds") >= 0) { "Sesión ${i + 1}: duración no válida" }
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
            dao.addExercise(Exercise(workoutId = parent, name = row.getString("name"), sets = row.optInt("sets", 3), reps = row.optString("reps", ""), weightKg = if (row.isNull("weightKg")) null else row.optDouble("weightKg"), durationSeconds = if (row.isNull("durationSeconds")) null else row.optInt("durationSeconds"), distanceKm = if (row.isNull("distanceKm")) null else row.optDouble("distanceKm"), exerciseType = row.optString("exerciseType", "Fuerza"), restSeconds = row.optInt("restSeconds", 60), notes = row.optString("notes")))
        }
        val sessions = data.optJSONArray("sessions") ?: JSONArray()
        for (i in 0 until sessions.length()) { val row = sessions.getJSONObject(i); dao.addSession(WorkoutSession(workoutName = row.optString("workoutName", "Sesión"), startedAt = row.optLong("startedAt", System.currentTimeMillis()), durationSeconds = row.optInt("durationSeconds"), setsCompleted = row.optInt("setsCompleted"), notes = row.optString("notes"))) }
        val weights = data.optJSONArray("weights") ?: JSONArray()
        for (i in 0 until weights.length()) { val row = weights.getJSONObject(i); dao.addWeight(WeightEntry(kilograms = row.getDouble("kilograms"), recordedAt = row.optLong("recordedAt", System.currentTimeMillis()), notes = row.optString("notes"))) }
        val foods = data.optJSONArray("foods") ?: JSONArray()
        for (i in 0 until foods.length()) { val row = foods.getJSONObject(i); dao.addFood(FoodEntry(name = row.getString("name"), meal = row.optString("meal", "Comida"), recordedAt = row.optLong("recordedAt", System.currentTimeMillis()), quantity = if (row.isNull("quantity")) null else row.optString("quantity"), calories = if (row.isNull("calories")) null else row.optInt("calories"), proteinGrams = if (row.isNull("proteinGrams")) null else row.optDouble("proteinGrams"), carbohydratesGrams = if (row.isNull("carbohydratesGrams")) null else row.optDouble("carbohydratesGrams"), fatGrams = if (row.isNull("fatGrams")) null else row.optDouble("fatGrams"), notes = row.optString("notes"))) }
        val goals = data.optJSONArray("goals") ?: JSONArray()
        for (i in 0 until goals.length()) { val row = goals.getJSONObject(i); dao.addGoal(Goal(name = row.getString("name"), target = row.optString("target"), createdAt = row.optLong("createdAt", System.currentTimeMillis()), active = row.optBoolean("active", true))) }
    }
}
