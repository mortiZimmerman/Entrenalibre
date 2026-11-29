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
import kotlinx.coroutines.launch
import org.entrenalibre.app.data.*
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dao = (application as EntrenaLibreApp).database.trainingDao()
        setContent { EntrenaLibreTheme { EntrenaLibre(dao) } }
    }
}

private val tabs = listOf("Inicio", "Entrenos", "Progreso", "Comidas", "Perfil")

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun EntrenaLibre(dao: TrainingDao) {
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
    LaunchedEffect(banner) { banner?.let { snackbarHostState.showSnackbar(it); banner = null } }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch { runCatching { context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(CsvPlans.export(workouts, workouts.flatMap { w -> dao.exercises(w.id) })) } }.onSuccess { banner = "Plan exportado" }.onFailure { banner = "No se pudo exportar: ${it.localizedMessage}" } }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: error("No se pudo leer el archivo") }
                .onSuccess { source ->
                    if (source.trimStart().startsWith("{")) runCatching { BackupCodec.decode(source) }.onSuccess { pendingBackup = it; dialog = "Restaurar backup" }.onFailure { banner = "Copia no válida: ${it.localizedMessage}" }
                    else runCatching { CsvPlans.parse(source) }.onSuccess { records -> records.groupBy { it.plan }.forEach { (plan, rows) -> val id = dao.addWorkout(Workout(name = plan)); rows.forEach { dao.addExercise(Exercise(workoutId = id, name = it.exercise, sets = it.sets, reps = it.reps, notes = it.notes)) } }; banner = "Importados ${records.size} ejercicios" }.onFailure { banner = "CSV no válido: ${it.localizedMessage}" }
                }
                .onFailure { banner = "No se pudo leer el archivo: ${it.localizedMessage}" }
        }
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { runCatching { val json = BackupCodec.encode(dao); context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(json.toString(2)) } ?: error("No se pudo guardar el archivo") }.onSuccess { banner = "Copia de seguridad creada" }.onFailure { banner = "No se pudo crear la copia: ${it.localizedMessage}" } }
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
                    item { Text("Tus entrenamientos", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton(onClick = { dialog = "Nuevo entrenamiento" }) { Text("Crear") }; OutlinedButton(onClick = { importLauncher.launch(arrayOf("text/*", "application/vnd.ms-excel")) }) { Text("Importar CSV") }; OutlinedButton(onClick = { exportLauncher.launch("entrenalibre-plan.csv") }) { Text("Exportar") } } }
                    item { OutlinedButton(onClick = { exportLauncher.launch("plantilla-entrenalibre.csv") }) { Text("Descargar plantilla CSV") } }
                    if (workouts.isEmpty()) item { EmptyCard("Todavía no hay entrenamientos", "Crea el primero y añade ejercicios a tu medida.", "Crear entrenamiento") { dialog = "Nuevo entrenamiento" } }
                    items(workouts, key = { it.id }) { workout -> WorkoutCard(workout, dao, onStart = { selectedWorkout = workout; dialog = "Sesión" }, onEdit = { selectedWorkout = workout; dialog = "Editar entrenamiento" }, onDuplicate = { scope.launch { val copyId = dao.addWorkout(workout.copy(id = 0, name = "${workout.name} (copia)", createdAt = System.currentTimeMillis())); dao.exercises(workout.id).forEach { dao.addExercise(it.copy(id = 0, workoutId = copyId)) }; banner = "Entrenamiento duplicado" } }, onDelete = { scope.launch { dao.deleteWorkout(workout) } }, onExercise = { selectedWorkout = workout; dialog = "Añadir ejercicio" }) }
                }
                "Progreso" -> {
                    item { Text("Progreso personal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    item { SummaryCard("Sesiones", "${sessions.size} entrenamientos guardados", if (sessions.isEmpty()) "Empieza cuando quieras" else "Último: ${formatDate(sessions.first().startedAt)}") {} }
                    item { SummaryCard("Peso", weights.firstOrNull()?.let { "${it.kilograms} kg · ${formatDate(it.recordedAt)}" } ?: "Sin registros de peso", "Añadir registro") { dialog = "Registrar peso" } }
                    item { Text("Evolución del peso", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
                    item { Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(7, 30, 90, 180, 365, 0).forEach { days -> FilterChip(selected = weightPeriod == days, onClick = { weightPeriod = days }, label = { Text(if (days == 0) "Todo" else "${days}d") }) } } }
                    item { WeightChart(weights.filter { weightPeriod == 0 || System.currentTimeMillis() - it.recordedAt <= weightPeriod.toLong() * 24 * 60 * 60 * 1000 }, onAdd = { dialog = "Registrar peso" }) }
                    item { SummaryCard("Objetivos", if (goals.isEmpty()) "Crea objetivos flexibles, a tu ritmo." else goals.joinToString(" · ") { it.name }, "Crear objetivo") { dialog = "Crear objetivo" } }
                    items(sessions.take(30)) { SummaryCard(it.workoutName, "${it.durationSeconds / 60} min · ${it.setsCompleted} series · ${formatDate(it.startedAt)}", it.notes.ifBlank { "Sesión completada" }) {} }
                }
                "Comidas" -> {
                    item { Text("Alimentación flexible", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
                    item { Text("Registra lo que quieras, sin calorías ni objetivos obligatorios.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    item { Button(onClick = { dialog = "Registrar comida" }) { Text("Añadir comida") } }
                    if (foods.isEmpty()) item { EmptyCard("Sin registros todavía", "Puedes registrar comidas sin calorías ni macros.", "Añadir comida") { dialog = "Registrar comida" } }
                    items(foods) { SummaryCard(it.name, "${it.meal} · ${formatDate(it.recordedAt)}", it.notes.ifBlank { "" }) {} }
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
        "Nuevo entrenamiento" -> FormDialog("Nuevo entrenamiento", listOf("Nombre", "Categoría", "Día", "Notas"), listOf("", "Fuerza", "Sin día", ""), onDismiss = { dialog = null }) { v -> if (v[0].isNotBlank()) scope.launch { dao.addWorkout(Workout(name = v[0], category = v[1].ifBlank { "Personalizado" }, day = v[2].ifBlank { "Sin día" }, notes = v[3])); banner = "Entrenamiento guardado" } }
        "Editar entrenamiento" -> selectedWorkout?.let { w -> FormDialog("Editar entrenamiento", listOf("Nombre", "Categoría", "Día", "Notas"), listOf(w.name, w.category, w.day, w.notes), onDismiss = { dialog = null }) { v -> if (v[0].isNotBlank()) scope.launch { dao.updateWorkout(w.copy(name = v[0], category = v[1], day = v[2], notes = v[3])); banner = "Entrenamiento actualizado" } } }
        "Añadir ejercicio" -> FormDialog("Añadir ejercicio · ${selectedWorkout?.name.orEmpty()}", listOf("Nombre", "Series", "Repeticiones", "Peso kg (opcional)", "Descanso segundos"), listOf("", "3", "8–12", "", "60"), onDismiss = { dialog = null }) { v -> selectedWorkout?.let { w -> if (v[0].isNotBlank()) scope.launch { dao.addExercise(Exercise(workoutId = w.id, name = v[0], sets = v[1].toIntOrNull()?.coerceAtLeast(1) ?: 3, reps = v[2], weightKg = v[3].toDoubleOrNull(), restSeconds = v[4].toIntOrNull() ?: 60)); banner = "Ejercicio añadido" } } }
        "Registrar peso" -> FormDialog("Registrar peso", listOf("Peso en kg", "Notas (opcional)"), listOf("", ""), onDismiss = { dialog = null }) { v -> v[0].toDoubleOrNull()?.takeIf { it > 0 }?.let { kg -> scope.launch { dao.addWeight(WeightEntry(kilograms = kg, notes = v[1])); banner = "Registro guardado" } } }
        "Registrar comida" -> FormDialog("Registrar comida", listOf("Nombre", "Momento (desayuno, comida…)", "Notas (opcional)"), listOf("", "Comida", ""), onDismiss = { dialog = null }) { v -> if (v[0].isNotBlank()) scope.launch { dao.addFood(FoodEntry(name = v[0], meal = v[1].ifBlank { "Comida" }, notes = v[2])); banner = "Comida guardada" } }
        "Crear objetivo" -> FormDialog("Crear objetivo", listOf("Objetivo", "Meta (texto libre)"), listOf("", ""), onDismiss = { dialog = null }) { v -> if (v[0].isNotBlank()) scope.launch { dao.addGoal(Goal(name = v[0], target = v[1])); banner = "Objetivo guardado" } }
        "Sesión" -> selectedWorkout?.let { w -> SessionDialog(w, dao, onDismiss = { dialog = null }, onDone = { banner = "Entrenamiento guardado" }) }
        "Accesos rápidos" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("¿Qué quieres hacer?") }, text = { Column { listOf("Nuevo entrenamiento", "Registrar peso", "Registrar comida", "Crear objetivo").forEach { TextButton(onClick = { dialog = it }) { Text(it) } }; TextButton(onClick = { dialog = null; importLauncher.launch(arrayOf("text/*")) }) { Text("Importar CSV") }; TextButton(onClick = { dialog = null; exportLauncher.launch("entrenalibre-plan.csv") }) { Text("Exportar CSV") } } }, confirmButton = { TextButton(onClick = { dialog = null }) { Text("Cerrar") } })
        "FAQ" -> InfoDialog("Preguntas frecuentes", "¿Es gratuita? Sí, es gratuita y sin anuncios.\n\n¿Necesito registrarme? No.\n\n¿Se envían mis datos a Internet? No; se guardan localmente.\n\n¿Cómo importo desde Excel? Guarda el plan como CSV UTF-8 y usa Importar CSV.\n\n¿Es una aplicación médica? No ofrece recomendaciones ni diagnósticos médicos.\n\n¿Cómo hago una copia? Usa Crear copia de seguridad JSON en Perfil.") { dialog = null }
        "Eliminar datos" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Eliminar todos los datos") }, text = { Text("Se borrarán entrenamientos, sesiones, comidas, peso y objetivos guardados en este dispositivo. Esta acción no se puede deshacer.") }, confirmButton = { TextButton(onClick = { scope.launch { dao.clearWorkouts(); dao.clearExercises(); dao.clearSessions(); dao.clearWeights(); dao.clearFoods(); dao.clearGoals(); banner = "Datos eliminados" }; dialog = null }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } }, dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancelar") } })
        "Restaurar backup" -> AlertDialog(onDismissRequest = { dialog = null; pendingBackup = null }, title = { Text("Restaurar copia") }, text = { Text("Se añadirán ${pendingBackup?.optJSONArray("workouts")?.length() ?: 0} entrenamientos y sus registros a los datos actuales. No se sobrescribirá ni eliminará información existente.") }, confirmButton = { TextButton(onClick = { val bundle = pendingBackup; dialog = null; pendingBackup = null; if (bundle != null) scope.launch { runCatching { BackupCodec.restore(bundle, dao) }.onSuccess { banner = "Copia restaurada" }.onFailure { banner = "Restauración incompleta: ${it.localizedMessage}" } } }) { Text("Añadir datos") } }, dismissButton = { TextButton(onClick = { dialog = null; pendingBackup = null }) { Text("Cancelar") } })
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
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { Text(workout.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold); Text("${workout.category} · ${workout.day}", color = MaterialTheme.colorScheme.onSurfaceVariant); if (workout.notes.isNotBlank()) Text(workout.notes); if (exercises.isNotEmpty()) { Text("${exercises.size} ejercicios", style = MaterialTheme.typography.labelLarge); exercises.forEach { Text("• ${it.name} · ${it.sets} × ${it.reps}${it.weightKg?.let { kg -> " · $kg kg" }.orEmpty()}") } }; Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) { Button(onClick = onStart) { Text("Empezar") }; OutlinedButton(onClick = onExercise) { Text("Ejercicio +") }; IconButton(onClick = onEdit, modifier = Modifier.semantics { contentDescription = "Editar ${workout.name}" }) { Icon(Icons.Default.Edit, "Editar") }; IconButton(onClick = onDuplicate, modifier = Modifier.semantics { contentDescription = "Duplicar ${workout.name}" }) { Icon(Icons.Default.ContentCopy, "Duplicar") }; IconButton(onClick = onDelete, modifier = Modifier.semantics { contentDescription = "Eliminar ${workout.name}" }) { Icon(Icons.Default.DeleteOutline, "Eliminar") } } } }
}

@Composable private fun FormDialog(title: String, labels: List<String>, initial: List<String>, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    val values = remember(title) { mutableStateListOf(*initial.toTypedArray()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { labels.forEachIndexed { i, label -> OutlinedTextField(value = values[i], onValueChange = { values[i] = it }, label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = true) } } }, confirmButton = { TextButton(onClick = { onSave(values.toList()); onDismiss() }) { Text("Guardar") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

@Composable private fun InfoDialog(title: String, body: String, onDismiss: () -> Unit) { AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) }, confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } }) }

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
            Text("Serie $setNumber de ${active.sets} · ${active.reps} repeticiones${active.weightKg?.let { " · $it kg" }.orEmpty()}")
            if (restLeft > 0) { Text("Descanso: ${restLeft}s"); TextButton(onClick = { restLeft = 0 }) { Text("Saltar descanso") } }
            else Button(onClick = { completed++; if (setNumber >= active.sets) { current++; setNumber = 1 } else setNumber++; restLeft = active.restSeconds }) { Text("Completar serie") }
        } else Text(if (exercises.isEmpty()) "Añade ejercicios antes de comenzar para seguir series." else "Has completado todos los ejercicios. Puedes terminar cuando quieras.")
        Text("$completed series completadas")
        OutlinedTextField(notes, { notes = it }, label = { Text("Notas o sensaciones (opcional)") })
    } }, confirmButton = { TextButton(onClick = { paused = !paused }) { Text(if (paused) "Continuar" else "Pausar") }; TextButton(onClick = { scope.launch { dao.addSession(WorkoutSession(workoutName = workout.name, startedAt = started, durationSeconds = elapsed, setsCompleted = completed, notes = notes)); onDone(); onDismiss() } }) { Text("Terminar") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Salir") } })
}

private fun greeting() = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) { in 5..11 -> "Buenos días"; in 12..19 -> "Buenas tardes"; else -> "Buenas noches" }
private fun formatDate(time: Long) = SimpleDateFormat("d MMM", Locale.forLanguageTag("es")).format(Date(time))

internal data class CsvRecord(val plan: String, val exercise: String, val sets: Int, val reps: String, val notes: String)
internal object CsvPlans {
    fun export(workouts: List<Workout>, exercises: List<Exercise>): String = buildString {
        appendLine("plan_name,day,workout_name,exercise_name,exercise_type,sets,reps,weight,duration_seconds,distance,rest_seconds,notes")
        workouts.forEach { workout -> val own = exercises.filter { it.workoutId == workout.id }; if (own.isEmpty()) appendLine(listOf(workout.name, workout.day, workout.name, "", workout.category, "", "", "", "", "", "", workout.notes).joinToString(",") { quote(it) }); own.forEach { ex -> appendLine(listOf(workout.name, workout.day, workout.name, ex.name, workout.category, ex.sets.toString(), ex.reps, ex.weightKg?.toString().orEmpty(), ex.durationSeconds?.toString().orEmpty(), "", ex.restSeconds.toString(), ex.notes).joinToString(",") { quote(it) }) } }
    }
    fun parse(csv: String): List<CsvRecord> {
        val rows = parseRows(csv).filter { it.any(String::isNotBlank) }; require(rows.size > 1) { "El CSV no contiene filas de datos" }
        val headers = rows.first().map { it.trim().lowercase(Locale.ROOT) }; val planIdx = headers.indexOf("plan_name"); val exerciseIdx = headers.indexOf("exercise_name"); require(planIdx >= 0 && exerciseIdx >= 0) { "Faltan las columnas plan_name y exercise_name" }
        return rows.drop(1).mapIndexedNotNull { index, row -> if (row.getOrNull(exerciseIdx).isNullOrBlank()) null else { require(row.size > maxOf(planIdx, exerciseIdx)) { "Fila ${index + 2}: faltan columnas" }; val sets = headers.indexOf("sets").let { row.getOrNull(it)?.toIntOrNull() ?: 3 }; require(sets in 1..100) { "Fila ${index + 2}: series fuera de rango" }; CsvRecord(row[planIdx].ifBlank { "Plan importado" }, row[exerciseIdx], sets, row.getOrNull(headers.indexOf("reps")) ?: "", row.getOrNull(headers.indexOf("notes")) ?: "") } }.also { require(it.isNotEmpty()) { "No se encontraron ejercicios válidos" } }
    }
    private fun quote(value: String) = "\"${value.replace("\"", "\"\"")}\""
    private fun parseRows(input: String): List<List<String>> {
        val text = input.removePrefix("\uFEFF"); val header = text.lineSequence().firstOrNull().orEmpty(); val delimiter = if ((header.count { it == ';' }) > header.count { it == ',' }) ';' else ','
        val rows = mutableListOf<MutableList<String>>(); var row = mutableListOf<String>(); val cell = StringBuilder(); var quoted = false; var i = 0
        while (i < text.length) { val c = text[i]; when { c == '"' && quoted && i + 1 < text.length && text[i + 1] == '"' -> { cell.append('"'); i++ }; c == '"' -> quoted = !quoted; c == delimiter && !quoted -> { row.add(cell.toString()); cell.clear() }; (c == '\n' || c == '\r') && !quoted -> { if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++; row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf() }; else -> cell.append(c) }; i++ }
        require(!quoted) { "Comillas sin cerrar en el CSV" }; if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }; return rows
    }
}
