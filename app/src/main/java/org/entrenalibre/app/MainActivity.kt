package org.entrenalibre.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.room.withTransaction
import kotlinx.coroutines.launch
import org.entrenalibre.app.data.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = (application as EntrenaLibreApp).database
        setContent { EntrenaLibreTheme { EntrenaLibre(database) } }
    }
}

private val tabs = listOf("Inicio", "Entrenos", "Progreso", "Comidas", "Perfil")
private val weekDays = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun EntrenaLibre(database: AppDatabase) {
    val dao = database.trainingDao()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val workouts by dao.workouts().collectAsState(initial = emptyList())
    val sessions by dao.sessions().collectAsState(initial = emptyList())
    val weights by dao.weights().collectAsState(initial = emptyList())
    val foods by dao.foods().collectAsState(initial = emptyList())
    val goals by dao.goals().collectAsState(initial = emptyList())
    val snackbarHostState = remember { SnackbarHostState() }
    var tab by remember { mutableStateOf("Inicio") }
    var dialog by remember { mutableStateOf<String?>(null) }
    var selectedWorkout by remember { mutableStateOf<Workout?>(null) }
    var banner by remember { mutableStateOf<String?>(null) }
    var pendingBackup by remember { mutableStateOf<JSONObject?>(null) }
    var weightPeriod by remember { mutableIntStateOf(30) }
    var exportingTemplate by remember { mutableStateOf(false) }
    var weeklyPlan by remember { mutableStateOf(false) }
    var planningDay by remember { mutableStateOf("Lunes") }
    LaunchedEffect(banner) { banner?.let { snackbarHostState.showSnackbar(it); banner = null } }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val template = exportingTemplate
        exportingTemplate = false
        if (uri != null) scope.launch { runCatching { val csv = if (template) CsvPlans.template() else CsvPlans.export(workouts, workouts.flatMap { w -> dao.exercises(w.id) }); context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(csv) } ?: error("No se pudo guardar el archivo") }.onSuccess { banner = if (template) "Plantilla descargada" else "Plan exportado" }.onFailure { banner = "No se pudo exportar: ${it.localizedMessage}" } }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("No se pudo leer el archivo") }
                .onSuccess { source ->
                    if (source.length > 10 * 1024 * 1024) banner = "El archivo supera el máximo de 10 MB"
                    else if (source.trimStart().startsWith("{")) runCatching { BackupCodec.decode(source) }.onSuccess { pendingBackup = it; dialog = "Restaurar backup" }.onFailure { banner = "Copia no válida: ${it.localizedMessage}" }
                    else runCatching { require(source.length <= 10 * 1024 * 1024) { "El archivo supera el máximo de 10 MB" }; CsvPlans.parse(source) }.onSuccess { records -> runCatching { database.withTransaction { records.groupBy { Triple(it.plan, it.day, it.workout.ifBlank { it.plan }) }.forEach { (_, rows) -> val first = rows.first(); val id = dao.addWorkout(Workout(name = first.workout.ifBlank { first.plan }, category = "Personalizado", day = first.day.ifBlank { "Sin día" })); rows.forEach { dao.addExercise(Exercise(workoutId = id, name = it.exercise, sets = it.sets, reps = it.reps, weightKg = it.weight, durationSeconds = it.durationSeconds, distanceKm = it.distanceKm, exerciseType = it.type.ifBlank { "Personalizado" }, restSeconds = it.restSeconds, notes = it.notes)) } } } }.onSuccess { banner = "Importados ${records.size} ejercicios" }.onFailure { banner = "Error al guardar CSV: ${it.localizedMessage}" } }.onFailure { banner = "CSV no válido: ${it.localizedMessage}" }
                }
                .onFailure { banner = "No se pudo leer el archivo: ${it.localizedMessage}" }
        }
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { runCatching { val json = database.withTransaction { BackupCodec.encode(dao) }; context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(json.toString(2)) } ?: error("No se pudo guardar el archivo") }.onSuccess { banner = "Copia de seguridad creada" }.onFailure { banner = "No se pudo crear la copia: ${it.localizedMessage}" } }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("EntrenaLibre", fontWeight = FontWeight.Bold) }, actions = { IconButton(onClick = { dialog = "Accesos rápidos" }, modifier = Modifier.semantics { contentDescription = "Crear o importar datos" }) { Icon(Icons.Default.Add, "Crear") } }) },
        bottomBar = { NavigationBar { tabs.forEach { item -> NavigationBarItem(selected = tab == item, onClick = { tab = item }, icon = { Icon(when(item) { "Inicio" -> Icons.Default.Home; "Entrenos" -> Icons.Default.FitnessCenter; "Progreso" -> Icons.Default.Insights; "Comidas" -> Icons.Default.Restaurant; else -> Icons.Default.Settings }, item) }, label = { Text(item) }) } } },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = { if (tab != "Perfil") FloatingActionButton(onClick = { dialog = when(tab) { "Entrenos" -> "Nuevo entrenamiento"; "Progreso" -> "Registrar peso"; "Comidas" -> "Registrar comida"; else -> "Accesos rápidos" } }, modifier = Modifier.semantics { contentDescription = "Añadir información" }) { Icon(Icons.Default.Add, "Añadir") } }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(top = 18.dp, bottom = 24.dp)) {
            when(tab) {
                "Inicio" -> {
                    item { Text(greeting(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold) }
                    item { Text(SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("es")).format(Date()).replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    item { SummaryCard("Tu ritmo, tus reglas", "Tu progreso empieza cuando quieras. Entrena, descansa y adapta el plan a tu día.", "Crear entrenamiento") { tab = "Entrenos"; dialog = "Nuevo entrenamiento" } }
                    item { SummaryCard("Esta semana", "${sessions.count { System.currentTimeMillis() - it.startedAt < 7L * 24 * 60 * 60 * 1000 }} entrenamientos completados", "Ver progreso") { tab = "Progreso" } }
                    item { SummaryCard("Tu plan", if (workouts.isEmpty()) "Aún no has creado entrenamientos." else "${workouts.size} entrenamientos guardados", "Ver entrenamientos") { tab = "Entrenos" } }
                }
                "Entrenos" -> {
                    if (weeklyPlan) {
                        item { Text("Plan semanal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                        item { OutlinedButton(onClick = { weeklyPlan = false }) { Text("Volver a entrenamientos") } }
                        weekDays.forEach { day ->
                            val assigned = workouts.filter { it.day.equals(day, ignoreCase = true) }
                            item(key = "week-$day") { Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(day, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold); if (assigned.isEmpty()) Text("Descanso o día libre", color = MaterialTheme.colorScheme.onSurfaceVariant) else assigned.forEach { Text("• ${it.name}") }; if (workouts.isNotEmpty()) OutlinedButton(onClick = { planningDay = day; dialog = "Asignar entrenamiento" }) { Text("Asignar entrenamiento") } } } }
                        }
                        item { Text("Los días sin entrenamiento asignado se mantienen como descanso o día libre.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else {
                        item { Text("Tus entrenamientos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                        item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = { dialog = "Nuevo entrenamiento" }) { Text("Crear") }; OutlinedButton(onClick = { weeklyPlan = true }) { Text("Plan semanal") }; OutlinedButton(onClick = { importLauncher.launch(arrayOf("text/*", "application/vnd.ms-excel")) }) { Text("Importar CSV") }; OutlinedButton(onClick = { exportLauncher.launch("entrenalibre-plan.csv") }) { Text("Exportar") } } }
                        item { OutlinedButton(onClick = { exportingTemplate = true; exportLauncher.launch("plantilla-entrenalibre.csv") }) { Text("Descargar plantilla CSV") } }
                        if (workouts.isEmpty()) item { EmptyCard("Todavía no hay entrenamientos", "Crea el primero y añade ejercicios a tu medida.", "Crear entrenamiento") { dialog = "Nuevo entrenamiento" } }
                        items(workouts, key = { workout -> "workout-${workout.id}" }) { workout -> WorkoutCard(workout, dao, onStart = { selectedWorkout = workout; dialog = "Sesión" }, onEdit = { selectedWorkout = workout; dialog = "Editar entrenamiento" }, onDuplicate = { scope.launch { database.withTransaction { val copyId = dao.addWorkout(workout.copy(id = 0, name = "${workout.name} (copia)", createdAt = System.currentTimeMillis())); dao.exercises(workout.id).forEach { dao.addExercise(it.copy(id = 0, workoutId = copyId)) } }; banner = "Entrenamiento duplicado" } }, onDelete = { selectedWorkout = workout; dialog = "Eliminar entrenamiento" }, onExercise = { selectedWorkout = workout; dialog = "Añadir ejercicio" }) }
                    }
                }
                "Progreso" -> {
                    item { Text("Progreso personal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    item { SummaryCard("Sesiones", "${sessions.size} entrenamientos guardados", if (sessions.isEmpty()) "Crear entrenamiento" else "Ver entrenamientos") { if (sessions.isEmpty()) dialog = "Nuevo entrenamiento" else tab = "Entrenos" } }
                    item { SummaryCard("Peso", weights.firstOrNull()?.let { "${it.kilograms} kg · ${formatDate(it.recordedAt)}" } ?: "Sin registros de peso", "Añadir registro") { dialog = "Registrar peso" } }
                    item { Text("Evolución del peso", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                    item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(7, 30, 90, 180, 365, 0).forEach { days -> FilterChip(selected = weightPeriod == days, onClick = { weightPeriod = days }, label = { Text(if (days == 0) "Todo" else "${days}d") }) } } }
                    item { WeightChart(weights.filter { weightPeriod == 0 || System.currentTimeMillis() - it.recordedAt <= weightPeriod.toLong() * 24 * 60 * 60 * 1000 }, onAdd = { dialog = "Registrar peso" }) }
                    item { SummaryCard("Objetivos", if (goals.isEmpty()) "Crea objetivos flexibles, a tu ritmo." else goals.joinToString(" · ") { it.name }, "Crear objetivo") { dialog = "Crear objetivo" } }
                    items(sessions.take(30)) { SummaryCard(it.workoutName, "${it.durationSeconds / 60} min · ${it.setsCompleted} series · ${formatDate(it.startedAt)}${it.notes.takeIf(String::isNotBlank)?.let { note -> "\n$note" }.orEmpty()}", "", {}) }
                }
                "Comidas" -> {
                    item { Text("Alimentación flexible", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    item { Text("Registra lo que quieras, sin calorías ni objetivos obligatorios.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    item { Button(onClick = { dialog = "Registrar comida" }) { Text("Añadir comida") } }
                    if (foods.isEmpty()) item { EmptyCard("Sin registros todavía", "Puedes registrar comidas sin calorías ni macros.", "Añadir comida") { dialog = "Registrar comida" } }
                    items(foods) { SummaryCard(it.name, "${it.meal} · ${formatDate(it.recordedAt)}${it.quantity?.let { amount -> " · $amount" }.orEmpty()}${it.calories?.let { kcal -> " · $kcal kcal" }.orEmpty()}${it.notes.takeIf(String::isNotBlank)?.let { note -> "\n$note" }.orEmpty()}", "", {}) }
                }
                else -> {
                    item { Text("Perfil y ajustes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    item { SummaryCard("Privacidad", "Tus registros se guardan localmente en este dispositivo. La app no necesita cuenta ni conexión.", "") {} }
                    item { OutlinedButton(onClick = { backupLauncher.launch("entrenalibre-backup.json") }, modifier = Modifier.fillMaxWidth()) { Text("Crear copia de seguridad JSON") } }
                    item { OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Restaurar copia JSON o importar CSV") } }
                    item { OutlinedButton(onClick = { dialog = "FAQ" }, modifier = Modifier.fillMaxWidth()) { Text("Preguntas frecuentes") } }
                    item { OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://paypal.me/mauortiz2002"))) }.onFailure { banner = "No hay una aplicación para abrir el enlace" } }, modifier = Modifier.fillMaxWidth()) { Text("Apoya EntrenaLibre · PayPal") } }
                    item { Text("EntrenaLibre es gratuita, sin anuncios y sin suscripciones. Las donaciones son voluntarias.", style = MaterialTheme.typography.bodyMedium) }
                    item { OutlinedButton(onClick = { dialog = "Eliminar datos" }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("Eliminar todos mis datos") } }
                    item { Text("Tema automático según el sistema · Uso personal y comunitario no comercial.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }

    when(dialog) {
        "Nuevo entrenamiento" -> FormDialog("Nuevo entrenamiento", listOf("Nombre", "Categoría", "Día", "Notas"), listOf("", "Fuerza", "Sin día", ""), onDismiss = { dialog = null }) { v -> if (v[0].isBlank()) false else { scope.launch { dao.addWorkout(Workout(name = v[0].trim(), category = v[1].ifBlank { "Personalizado" }, day = v[2].ifBlank { "Sin día" }, notes = v[3])); banner = "Entrenamiento guardado" }; true } }
        "Editar entrenamiento" -> selectedWorkout?.let { w -> FormDialog("Editar entrenamiento", listOf("Nombre", "Categoría", "Día", "Notas"), listOf(w.name, w.category, w.day, w.notes), onDismiss = { dialog = null }) { v -> if (v[0].isBlank()) false else { scope.launch { dao.updateWorkout(w.copy(name = v[0].trim(), category = v[1], day = v[2], notes = v[3])); banner = "Entrenamiento actualizado" }; true } } }
        "Añadir ejercicio" -> FormDialog("Añadir ejercicio · ${selectedWorkout?.name.orEmpty()}", listOf("Nombre", "Series", "Repeticiones", "Peso kg (opcional)", "Descanso segundos", "Tipo", "Distancia km (opcional)", "Duración segundos (opcional)"), listOf("", "3", "8–12", "", "60", "Fuerza", "", ""), onDismiss = { dialog = null }) { v -> val sets = v[1].toIntOrNull(); val rest = v[4].toIntOrNull(); val weightOk = v[3].isBlank() || (v[3].toDoubleOrNull()?.let { it > 0 } == true); val distanceOk = v[6].isBlank() || (v[6].toDoubleOrNull()?.let { it > 0 } == true); val duration = v[7].toIntOrNull(); val durationOk = v[7].isBlank() || (duration != null && duration in 1..86400); val w = selectedWorkout; if (v[0].isBlank() || sets == null || sets !in 1..100 || rest == null || rest !in 0..3600 || !weightOk || !distanceOk || !durationOk || w == null) false else { scope.launch { dao.addExercise(Exercise(workoutId = w.id, name = v[0].trim(), sets = sets, reps = v[2], weightKg = v[3].toDoubleOrNull(), exerciseType = v[5].ifBlank { "Fuerza" }, distanceKm = v[6].toDoubleOrNull(), durationSeconds = duration, restSeconds = rest)); banner = "Ejercicio añadido" }; true } }
        "Registrar peso" -> FormDialog("Registrar peso", listOf("Peso en kg", "Notas (opcional)"), listOf("", ""), onDismiss = { dialog = null }) { v -> val kg = v[0].toDoubleOrNull()?.takeIf { it > 0 }; if (kg == null) false else { scope.launch { dao.addWeight(WeightEntry(kilograms = kg, notes = v[1])); banner = "Registro guardado" }; true } }
        "Registrar comida" -> FormDialog("Registrar comida", listOf("Nombre", "Momento (desayuno, comida…)", "Cantidad (opcional)", "Calorías (opcional)", "Proteínas g (opcional)", "Carbohidratos g (opcional)", "Grasas g (opcional)", "Notas (opcional)"), listOf("", "Comida", "", "", "", "", "", ""), onDismiss = { dialog = null }) { v ->
            fun grams(index: Int): Double? = if (v[index].isBlank()) null else v[index].toDoubleOrNull()?.takeIf { it >= 0 }
            val kcal = if (v[3].isBlank()) null else v[3].toIntOrNull()?.takeIf { it >= 0 }
            val numbersOk = (v[3].isBlank() || kcal != null) && (4..6).all { v[it].isBlank() || grams(it) != null }
            if (v[0].isBlank() || !numbersOk) false else { scope.launch { dao.addFood(FoodEntry(name = v[0].trim(), meal = v[1].ifBlank { "Comida" }, quantity = v[2].ifBlank { null }, calories = kcal, proteinGrams = grams(4), carbohydratesGrams = grams(5), fatGrams = grams(6), notes = v[7])); banner = "Comida guardada" }; true }
        }
        "Crear objetivo" -> FormDialog("Crear objetivo", listOf("Objetivo", "Meta (texto libre)"), listOf("", ""), onDismiss = { dialog = null }) { v -> if (v[0].isBlank()) false else { scope.launch { dao.addGoal(Goal(name = v[0].trim(), target = v[1])); banner = "Objetivo guardado" }; true } }
        "Asignar entrenamiento" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Asignar a $planningDay") }, text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { workouts.forEach { workout -> TextButton(onClick = { scope.launch { database.withTransaction { dao.updateWorkout(workout.copy(day = planningDay)) }; banner = "${workout.name} asignado a $planningDay" }; dialog = null }) { Text(workout.name) } } } }, confirmButton = { TextButton(onClick = { dialog = null }) { Text("Cerrar") } })
        "Sesión" -> selectedWorkout?.let { w -> SessionDialog(w, dao, onDismiss = { dialog = null }, onDone = { banner = "Entrenamiento guardado" }) }
        "Accesos rápidos" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("¿Qué quieres hacer?") }, text = { Column { listOf("Nuevo entrenamiento", "Registrar peso", "Registrar comida", "Crear objetivo").forEach { TextButton(onClick = { dialog = it }) { Text(it) } }; TextButton(onClick = { dialog = null; importLauncher.launch(arrayOf("text/*")) }) { Text("Importar CSV") }; TextButton(onClick = { dialog = null; exportLauncher.launch("entrenalibre-plan.csv") }) { Text("Exportar CSV") } } }, confirmButton = { TextButton(onClick = { dialog = null }) { Text("Cerrar") } })
        "FAQ" -> FaqDialog { dialog = null }
        "Eliminar entrenamiento" -> selectedWorkout?.let { w -> AlertDialog(onDismissRequest = { dialog = null; selectedWorkout = null }, title = { Text("Eliminar entrenamiento") }, text = { Text("Se eliminará ${w.name} y sus ejercicios.") }, confirmButton = { TextButton(onClick = { scope.launch { dao.deleteWorkout(w); banner = "Entrenamiento eliminado" }; dialog = null; selectedWorkout = null }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { dialog = null; selectedWorkout = null }) { Text("Cancelar") } }) }
        "Eliminar datos" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Eliminar todos los datos") }, text = { Text("Se borrarán entrenamientos, sesiones, comidas, peso y objetivos guardados en este dispositivo. Esta acción no se puede deshacer.") }, confirmButton = { TextButton(onClick = { scope.launch { database.withTransaction { dao.clearWorkouts(); dao.clearExercises(); dao.clearSessions(); dao.clearWeights(); dao.clearFoods(); dao.clearGoals() }; banner = "Datos eliminados" }; dialog = null }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancelar") } })
        "Restaurar backup" -> AlertDialog(onDismissRequest = { dialog = null; pendingBackup = null }, title = { Text("Restaurar copia") }, text = { Text("Se añadirán ${pendingBackup?.optJSONArray("workouts")?.length() ?: 0} entrenamientos y sus registros a los datos actuales. No se sobrescribirá ni eliminará información existente.") }, confirmButton = { TextButton(onClick = { val bundle = pendingBackup; dialog = null; pendingBackup = null; if (bundle != null) scope.launch { runCatching { database.withTransaction { BackupCodec.restore(bundle, dao) } }.onSuccess { banner = "Copia restaurada" }.onFailure { banner = "No se pudo restaurar la copia: ${it.localizedMessage}" } } }) { Text("Añadir datos") } }, dismissButton = { TextButton(onClick = { dialog = null; pendingBackup = null }) { Text("Cancelar") } })
    }
}

@Composable private fun SummaryCard(title: String, detail: String, action: String, onClick: () -> Unit) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold); if (detail.isNotBlank()) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); if (action.isNotBlank()) TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) { Text(action) } } }
}

@Composable private fun EmptyCard(title: String, detail: String, action: String, onClick: () -> Unit) { Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.Start) { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Text(detail); Button(onClick = onClick) { Text(action) } } } }

@Composable private fun WeightChart(entries: List<WeightEntry>, onAdd: () -> Unit) {
    val ordered = entries.sortedBy { it.recordedAt }
    if (ordered.isEmpty()) { EmptyCard("Sin datos para este periodo", "Registra tu peso si te resulta útil. Este dato es opcional.", "Registrar peso", onAdd); return }
    val min = (ordered.minOf { it.kilograms } - 1.0).coerceAtLeast(0.0)
    val max = ordered.maxOf { it.kilograms } + 1.0
    val range = (max - min).coerceAtLeast(1.0)
    val summary = if (ordered.size < 2) "Un registro: ${ordered.last().kilograms} kilogramos el ${formatDate(ordered.last().recordedAt)}." else "${ordered.size} registros entre ${formatDate(ordered.first().recordedAt)} y ${formatDate(ordered.last().recordedAt)}. De ${ordered.first().kilograms} a ${ordered.last().kilograms} kilogramos."
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val lineColor = MaterialTheme.colorScheme.primary
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(summary, modifier = Modifier.semantics { contentDescription = "Gráfica de peso. $summary" }, style = MaterialTheme.typography.bodyMedium)
        Canvas(Modifier.fillMaxWidth().height(190.dp).semantics { contentDescription = "Gráfica de líneas con ${ordered.size} registros de peso" }) {
            val left = 12.dp.toPx(); val right = size.width - 12.dp.toPx(); val top = 12.dp.toPx(); val bottom = size.height - 12.dp.toPx()
            for (step in 0..4) { val y = top + (bottom - top) * step / 4; drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx()) }
            if (ordered.size == 1) { val y = bottom - ((ordered.first().kilograms - min) / range).toFloat() * (bottom - top); drawCircle(lineColor, radius = 6.dp.toPx(), center = Offset((left + right) / 2, y)) }
            else {
                val points = ordered.mapIndexed { index, entry -> Offset(left + index.toFloat() / (ordered.size - 1) * (right - left), bottom - ((entry.kilograms - min) / range).toFloat() * (bottom - top)) }
                points.zipWithNext().forEach { (a, b) -> drawLine(lineColor, a, b, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round) }
                points.forEach { drawCircle(lineColor, radius = 4.dp.toPx(), center = it) }
            }
        }
    } }
}

@Composable private fun WorkoutCard(workout: Workout, dao: TrainingDao, onStart: () -> Unit, onEdit: () -> Unit, onDuplicate: () -> Unit, onDelete: () -> Unit, onExercise: () -> Unit) {
    val exercises by dao.exerciseFlow(workout.id).collectAsState(initial = emptyList())
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text(workout.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold); Text("${workout.category} · ${workout.day}", color = MaterialTheme.colorScheme.onSurfaceVariant); if (workout.notes.isNotBlank()) Text(workout.notes); if (exercises.isNotEmpty()) { Text("${exercises.size} ejercicios", style = MaterialTheme.typography.labelLarge); exercises.forEach { Text("• ${it.name} · ${it.exerciseType} · ${it.sets} × ${it.reps}${it.weightKg?.let { kg -> " · $kg kg" }.orEmpty()}${it.distanceKm?.let { km -> " · $km km" }.orEmpty()}") } }; Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) { Button(onClick = onStart) { Text("Empezar") }; OutlinedButton(onClick = onExercise) { Text("Ejercicio +") }; IconButton(onClick = onEdit, modifier = Modifier.semantics { contentDescription = "Editar ${workout.name}" }) { Icon(Icons.Default.Edit, "Editar") }; IconButton(onClick = onDuplicate, modifier = Modifier.semantics { contentDescription = "Duplicar ${workout.name}" }) { Icon(Icons.Default.ContentCopy, "Duplicar") }; IconButton(onClick = onDelete, modifier = Modifier.semantics { contentDescription = "Eliminar ${workout.name}" }) { Icon(Icons.Default.DeleteOutline, "Eliminar") } } } }
}

@Composable private fun FormDialog(title: String, labels: List<String>, initial: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Boolean) {
    val values = remember(title) { mutableStateListOf(*initial.toTypedArray()) }
    var invalid by remember(title) { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { labels.forEachIndexed { i, label -> OutlinedTextField(value = values[i], onValueChange = { values[i] = it; invalid = false }, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true) }; if (invalid) Text("Revisa los campos obligatorios y los valores numéricos.", color = MaterialTheme.colorScheme.error) } }, confirmButton = { TextButton(onClick = { if (onSave(values.toList())) onDismiss() else invalid = true }) { Text("Guardar") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable private fun InfoDialog(title: String, body: String, onDismiss: () -> Unit) { AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }) }

private data class FaqItem(val question: String, val answer: String)
private val faqItems = listOf(
    FaqItem("¿EntrenaLibre es gratuita?", "Sí. No tiene anuncios, suscripciones ni funciones de pago. Las donaciones son voluntarias."),
    FaqItem("¿Necesito registrarme?", "No. Puedes usar la app sin crear una cuenta."),
    FaqItem("¿Dónde se guardan mis datos?", "En una base de datos local del dispositivo. La app no solicita permiso de Internet."),
    FaqItem("¿Cómo creo un entrenamiento?", "Ve a Entrenos, pulsa Crear y después añade los ejercicios que quieras."),
    FaqItem("¿Cómo importo desde Excel?", "Descarga la plantilla CSV, edítala en Excel o LibreOffice y guarda el archivo como CSV UTF-8. Después, pulsa Importar CSV."),
    FaqItem("¿Qué se importa desde CSV?", "Plan, día, entrenamiento, ejercicio, tipo, series, repeticiones, peso, duración, distancia, descanso y notas. La app añade los registros; no reemplaza los existentes."),
    FaqItem("¿Puedo usarla sin conexión?", "Sí. El registro y la planificación local funcionan sin conexión. El enlace de PayPal se abre en una aplicación externa."),
    FaqItem("¿Cómo hago y restauro una copia?", "En Perfil, usa Crear copia de seguridad JSON. Para restaurar, elige el archivo y confirma; los datos se añaden a los actuales."),
    FaqItem("¿Hay recordatorios?", "Todavía no están disponibles en esta versión."),
    FaqItem("¿La app ofrece recomendaciones médicas?", "No. Es una herramienta de registro y planificación, no diagnostica ni sustituye a profesionales de salud."),
    FaqItem("¿Cómo elimino mis datos?", "En Perfil, pulsa Eliminar todos mis datos y confirma la acción."),
    FaqItem("¿Cómo puedo contribuir o donar?", "Consulta el repositorio para contribuir. La donación opcional se abre mediante PayPal; no desbloquea funciones.")
)

@Composable private fun FaqDialog(onDismiss: () -> Unit) {
    var expanded by remember { mutableIntStateOf(-1) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Preguntas frecuentes") }, text = { LazyColumn(Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { items(faqItems.size) { index -> val item = faqItems[index]; Column { TextButton(onClick = { expanded = if (expanded == index) -1 else index }, modifier = Modifier.fillMaxWidth().semantics { contentDescription = if (expanded == index) "Contraer: ${item.question}" else "Ampliar: ${item.question}" }) { Text(item.question, modifier = Modifier.weight(1f)); Icon(if (expanded == index) Icons.Default.ExpandLess else Icons.Default.ExpandMore, "Mostrar respuesta") }; if (expanded == index) Text(item.answer, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyMedium) } } } }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } })
}

@Composable private fun SessionDialog(workout: Workout, dao: TrainingDao, onDismiss: () -> Unit, onDone: () -> Unit) {
    val exercises by dao.exerciseFlow(workout.id).collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope(); val started = remember { System.currentTimeMillis() }; var paused by remember { mutableStateOf(false) }; var elapsed by remember { mutableIntStateOf(0) }; var notes by remember { mutableStateOf("") }; var current by remember { mutableIntStateOf(0) }; var setNumber by remember { mutableIntStateOf(1) }; var completed by remember { mutableIntStateOf(0) }; var restLeft by remember { mutableIntStateOf(0) }
    LaunchedEffect(paused) { while (!paused) { kotlinx.coroutines.delay(1000); elapsed++ } }
    LaunchedEffect(restLeft, paused) { while (!paused && restLeft > 0) { kotlinx.coroutines.delay(1000); restLeft-- } }
    val active = exercises.getOrNull(current)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(workout.name) }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("${if (paused) "Pausado" else "En curso"} · ${elapsed / 60}:${(elapsed % 60).toString().padStart(2, '0')}", style = MaterialTheme.typography.titleMedium)
        if (active != null) {
            Text("Ejercicio ${current + 1} de ${exercises.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(active.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("${active.exerciseType} · Serie $setNumber de ${active.sets} · ${active.reps} repeticiones${active.weightKg?.let { " · $it kg" }.orEmpty()}${active.durationSeconds?.let { " · ${it}s" }.orEmpty()}${active.distanceKm?.let { " · ${it} km" }.orEmpty()}")
            if (restLeft > 0) { Text("Descanso: ${restLeft}s"); TextButton(onClick = { restLeft = 0 }) { Text("Saltar descanso") } }
            else Button(onClick = { completed++; if (setNumber >= active.sets) { current++; setNumber = 1 } else setNumber++; restLeft = active.restSeconds }) { Text("Completar serie") }
        } else Text(if (exercises.isEmpty()) "Añade ejercicios antes de comenzar para seguir series." else "Has completado todos los ejercicios. Puedes terminar cuando quieras.")
        Text("$completed series completadas")
        OutlinedTextField(notes, { notes = it }, label = { Text("Notas o sensaciones (opcional)") })
    } }, confirmButton = { TextButton(onClick = { paused = !paused }) { Text(if (paused) "Continuar" else "Pausar") }; TextButton(onClick = { scope.launch { dao.addSession(WorkoutSession(workoutName = workout.name, startedAt = started, durationSeconds = elapsed, setsCompleted = completed, notes = notes)); onDone(); onDismiss() } }) { Text("Terminar") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Salir") } })
}

private fun greeting() = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) { in 5..11 -> "Buenos días"; in 12..19 -> "Buenas tardes"; else -> "Buenas noches" }
private fun formatDate(time: Long) = SimpleDateFormat("d MMM", Locale.forLanguageTag("es")).format(Date(time))

internal data class CsvRecord(val plan: String, val day: String, val workout: String, val type: String, val exercise: String, val sets: Int, val reps: String, val weight: Double?, val durationSeconds: Int?, val distanceKm: Double?, val restSeconds: Int, val notes: String)
internal object CsvPlans {
    fun export(workouts: List<Workout>, exercises: List<Exercise>): String = buildString {
        append('\uFEFF')
        appendLine("plan_name,day,workout_name,exercise_name,exercise_type,sets,reps,weight,duration_seconds,distance,rest_seconds,notes")
        workouts.forEach { workout -> val own = exercises.filter { it.workoutId == workout.id }; if (own.isEmpty()) appendLine(listOf(workout.name, workout.day, workout.name, "", workout.category, "", "", "", "", "", "", workout.notes).joinToString(",") { quote(it) }); own.forEach { ex -> appendLine(listOf(workout.name, workout.day, workout.name, ex.name, ex.exerciseType, ex.sets.toString(), ex.reps, ex.weightKg?.toString().orEmpty(), ex.durationSeconds?.toString().orEmpty(), ex.distanceKm?.toString().orEmpty(), ex.restSeconds.toString(), ex.notes).joinToString(",") { quote(it) }) } }
    }
    fun template(): String = buildString {
        append('\uFEFF')
        appendLine("plan_name,day,workout_name,exercise_name,exercise_type,sets,reps,weight,duration_seconds,distance,rest_seconds,notes")
        appendLine("\"Mi plan\",Lunes,\"Fuerza inicial\",\"Sentadilla con peso corporal\",Fuerza,3,8-12,,,,60,\"Rango cómodo\"")
        appendLine("\"Mi plan\",Lunes,\"Fuerza inicial\",\"Marcha en el sitio\",Cardio,1,, ,120,0.5,30,\"Ritmo suave\"")
    }
    fun parse(csv: String): List<CsvRecord> {
        val rows = parseRows(csv).filter { it.any(String::isNotBlank) }; require(rows.size > 1) { "El CSV no contiene filas de datos" }
        val headers = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        require("plan_name" in headers && "exercise_name" in headers) { "Faltan las columnas plan_name y exercise_name" }
        fun field(row: List<String>, name: String): String = headers.indexOf(name).takeIf { it >= 0 }?.let { row.getOrNull(it)?.trim().orEmpty() }.orEmpty()
        return rows.drop(1).mapIndexedNotNull { index, row ->
            if (field(row, "exercise_name").isBlank()) null else {
                val line = index + 2
                fun optionalDouble(column: String): Double? = field(row, column).takeIf { it.isNotBlank() }?.toDoubleOrNull()?.also { require(it > 0) { "Fila $line: $column debe ser mayor que cero" } }
                    ?: if (field(row, column).isBlank()) null else error("Fila $line: $column no es un número válido")
                fun optionalInt(column: String): Int? = field(row, column).takeIf { it.isNotBlank() }?.toIntOrNull()?.also { require(it > 0) { "Fila $line: $column debe ser mayor que cero" } }
                    ?: if (field(row, column).isBlank()) null else error("Fila $line: $column no es un entero válido")
                val sets = optionalInt("sets") ?: 3; require(sets <= 100) { "Fila $line: series fuera de rango" }
                val rest = optionalInt("rest_seconds") ?: 60; require(rest <= 3600) { "Fila $line: descanso fuera de rango" }
                CsvRecord(field(row, "plan_name").ifBlank { "Plan importado" }, field(row, "day"), field(row, "workout_name"), field(row, "exercise_type"), field(row, "exercise_name"), sets, field(row, "reps"), optionalDouble("weight"), optionalInt("duration_seconds"), optionalDouble("distance"), rest, field(row, "notes"))
            }
        }.also { require(it.isNotEmpty()) { "No se encontraron ejercicios válidos" } }
    }
    private fun quote(value: String) = "\"${value.replace("\"", "\"\"")}\""
    private fun parseRows(input: String): List<List<String>> {
        val text = input.removePrefix("\uFEFF"); val header = text.lineSequence().firstOrNull().orEmpty(); val delimiter = if ((header.count { it == ';' }) > header.count { it == ',' }) ';' else ','
        val rows = mutableListOf<MutableList<String>>(); var row = mutableListOf<String>(); val cell = StringBuilder(); var quoted = false; var i = 0
        while (i < text.length) { val c = text[i]; when { c == '"' && quoted && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }; c == '"' && quoted -> quoted = false; c == '"' -> { require(cell.isEmpty()) { "Comillas fuera de posición en el CSV" }; quoted = true }; c == delimiter && !quoted -> { row.add(cell.toString()); cell.clear() }; (c == '\n' || c == '\r') && !quoted -> { if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++; row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf() }; else -> cell.append(c) }; i++ }
        require(!quoted) { "Comillas sin cerrar en el CSV" }; if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }; return rows
    }
}
