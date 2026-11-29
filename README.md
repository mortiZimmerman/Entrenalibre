# EntrenaLibre

Aplicación Android nativa en español para organizar entrenamiento y algunos registros de bienestar con almacenamiento local. La experiencia prioriza autonomía, descanso y uso sin cuenta.

> Estado: primera versión funcional en desarrollo. La base Android y varios flujos locales están implementados; todavía no cumple todos los criterios del documento de producto. Consulta [alcance y limitaciones](#alcance-actual).

## Capturas de ejemplo

Las siguientes capturas ilustran las pantallas principales y los flujos de EntrenaLibre. Los registros visibles en algunas imágenes son datos de ejemplo y no vienen precargados en la aplicación.

<p>
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/01-inicio.jpg" alt="Inicio con resumen semanal y accesos rápidos" width="190" />
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/02-acciones-rapidas.jpg" alt="Menú de creación rápida para entrenamientos, registros, objetivos e intercambio CSV" width="190" />
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/03-entrenamientos-vacio.jpg" alt="Sección de entrenamientos vacía con opciones para crear, planificar e importar" width="190" />
</p>

<p>
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/04-progreso-vacio.jpg" alt="Progreso sin registros de peso" width="190" />
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/05-alimentacion-vacia.jpg" alt="Sección de alimentación flexible en estado vacío" width="190" />
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/06-perfil-y-ajustes.jpg" alt="Perfil con privacidad, copias, FAQ y donaciones" width="190" />
</p>

<p>
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/07-entrenamientos-con-ejemplos.jpg" alt="Entrenamientos de ejemplo con ejercicios y controles" width="190" />
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/08-progreso-con-datos.jpg" alt="Gráfica de peso con datos de ejemplo" width="190" />
  <img src="https://raw.githubusercontent.com/mortiZimmerman/Entrenalibre/main/docs/screenshots/09-progreso-con-datos-continuacion.jpg" alt="Gráfica de peso y sección de objetivos con datos de ejemplo" width="190" />
</p>

## Funciones implementadas

- Inicio con estados vacíos y resumen basado en los registros locales.
- Crear, editar, duplicar, listar y eliminar entrenamientos; añadir ejercicios con series, repeticiones, peso, duración, distancia y descanso.
- Plan semanal de lunes a domingo para asignar entrenamientos guardados y ver los días libres.
- Modo de sesión con temporizador, seguimiento de series por ejercicio, descanso configurable, pausa, notas y guardado en historial.
- Registro opcional de peso, comidas, cantidad, calorías/macros opcionales y objetivos.
- Gráfica de peso basada en registros reales, con filtros de 7, 30, 90, 180, 365 días y todo el historial; incluye resumen textual accesible.
- Importación y exportación de planes CSV usando el selector de archivos de Android. El lector admite comillas, comas/punto y coma y saltos de línea.
- Exportación y restauración JSON versionadas de entrenamientos, ejercicios, sesiones, peso, comidas y objetivos. La restauración añade los datos y pide confirmación antes de importar.
- Tema claro/oscuro según Android, navegación inferior, etiquetas accesibles y donación PayPal voluntaria.
- Room como persistencia local; no se solicita acceso a red, cuenta ni permisos personales.

## Tecnologías

Kotlin, Jetpack Compose, Material 3, Room, Navigation Compose, Coroutines/Flow y Gradle Kotlin DSL.

## Requisitos y ejecución

- Android Studio reciente con JDK 17.
- Android SDK Platform 36 y Build Tools instalados.
- Gradle Wrapper incluido.

En Android Studio, abre la carpeta raíz y espera a la sincronización de Gradle. Desde terminal:

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest
.\gradlew.bat connectedDebugAndroidTest
.\gradlew.bat lintDebug
```

El APK debug, cuando se compile, queda en `app/build/outputs/apk/debug/app-debug.apk`. Para instalar en un dispositivo conectado, habilita depuración USB y ejecuta `./gradlew.bat installDebug`.

### APK release firmado

La variante release se firma si existe `release-signing.properties` en la raíz. Ese archivo y el keystore deben permanecer privados y fuera de Git. Para crear una clave en Windows:

```powershell
keytool -genkeypair -v -keystore "$env:USERPROFILE\.codex\keys\EntrenaLibre-release.jks" -alias entrenaLibre -keyalg RSA -keysize 4096 -validity 10000
```

Crea `release-signing.properties` localmente con las propiedades `storeFile`, `storePassword`, `keyAlias` y `keyPassword`; `storeFile` debe señalar al keystore. Luego compila:

```powershell
.\gradlew.bat assembleRelease
```

El APK firmado queda en `app/build/outputs/apk/release/app-release.apk`. Guarda una copia segura del keystore y sus contraseñas: son necesarias para publicar actualizaciones con la misma identidad. Si no existe el archivo local de firma, Gradle produce una variante release sin firmar, que no se puede instalar directamente.

## Importación y exportación CSV

Usa **Entrenos → Importar CSV** para elegir un CSV UTF-8. Las columnas requeridas son `plan_name` y `exercise_name`; `sets`, `reps` y `notes` son opcionales. Se aceptan coma o punto y coma como separador. Cada fila crea un ejercicio dentro del plan indicado. La opción **Descargar plantilla CSV** genera encabezados para abrir en Excel o LibreOffice. **Exportar** escribe el plan actual con las columnas completas de la plantilla.

La importación añade entrenamientos; no sobrescribe los existentes. Conserva día, nombre, tipo de ejercicio, series, repeticiones, peso, duración, distancia, descanso y notas. La app valida el archivo antes de importar, aunque aún no ofrece una pantalla de previsualización previa.

## Copias de seguridad

En Perfil, **Crear copia de seguridad JSON** exporta un JSON versionado con entrenamientos, ejercicios, sesiones, peso, comidas y objetivos. **Restaurar copia JSON o importar CSV** valida el formato y pide confirmación; la restauración añade los registros sin eliminarlos. Las preferencias de interfaz aún no forman parte del respaldo.

## Privacidad

Los datos se guardan en una base local Room. La aplicación no requiere conexión ni crea cuenta. Desinstalarla puede borrar los datos internos de Android; exporta una copia antes. La opción de eliminar datos borra los registros locales de la aplicación.

## Licencia

El código se distribuye bajo **PolyForm Noncommercial 1.0.0**. Permite usar, modificar y redistribuir el software con fines no comerciales, bajo los términos de la licencia. Restringe el uso comercial. No es una licencia aprobada por OSI, por lo que este proyecto se describe como software de uso libre no comercial y no como software de código abierto. La licencia no ofrece consejo legal; para uso comercial hay que solicitar permiso al titular.

## Donaciones

Las donaciones son voluntarias y no habilitan funciones. [PayPal](https://paypal.me/mauortiz2002).

## Contribuir

Consulta [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) y [PRIVACY.md](PRIVACY.md).

## Alcance actual

Siguen pendientes una biblioteca global de ejercicios, recordatorios/notificaciones, gráficas de entrenamientos (la de peso sí está implementada), rutinas múltiples/repetición y copia de semana, medidas corporales, fechas personalizables, unidades/preferencias de perfil, traducciones y detalle de cada serie en el historial. La app exporta una plantilla CSV compatible con Excel, pero no importa ni exporta libros XLSX. La importación CSV valida antes de escribir, pero no muestra previsualización. TalkBack no se ha validado manualmente; faltan pruebas UI amplias de formularios, agenda, backup, accesibilidad y navegación en varios tamaños de pantalla.
