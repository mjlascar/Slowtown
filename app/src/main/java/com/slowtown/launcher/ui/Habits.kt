package com.slowtown.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.slowtown.launcher.apps.HabitKind
import com.slowtown.launcher.apps.HabitPlan
import com.slowtown.launcher.apps.Habits
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

// Los colores de los cuadraditos de GitHub en modo oscuro.
private val DONE = Color(0xFF39D353)
private val EMPTY = Color(0xFF161B22)
private val OUTLINE = Color(0xFF3D444D)

private val CELL = 24.dp
private val MIN_CELL = 18.dp
private val GAP = 5.dp
private val COUNT = 34.dp
private val FLAME = 30.dp
private val FLAME_GAP = 6.dp
private val BUTTON = 40.dp
private val BUTTON_GAP = 14.dp

// Las semanas de racha en que el fuego llega a cada color: de una brasa (la
// primera semana) a un fuego fuerte (doce o más).
private val FLAME_STOPS = listOf(
    1 to Color(0xFF8A6420),
    3 to Color(0xFFD9921F),
    5 to Color(0xFFFFA21A),
    8 to Color(0xFFFF6A13),
    12 to Color(0xFFFF3311),
)

/**
 * Los hábitos en Inicio: una fila por hábito con la racha (un fuego con las
 * semanas que lleva cumpliendo la meta), los últimos 7 días (hoy a la
 * derecha, como en GitHub), cuánto lleva contra la meta, y a la derecha de
 * todo el botón que marca hoy, pegado al cuadradito que prende. Tocar los
 * cuadraditos abre el resumen.
 *
 * @param alignment dónde van a lo ancho, si sobra lugar («Cómo se ve Inicio»).
 */
@Composable
fun HabitsWidget(
    plan: List<HabitPlan>,
    marks: Map<HabitKind, Set<LocalDate>>,
    today: LocalDate,
    onToggleToday: (HabitKind) -> Unit,
    onOpen: () -> Unit,
    alignment: Alignment.Horizontal = Alignment.Start,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val place = Modifier
            .fillMaxWidth()
            .wrapContentWidth(alignment)
        // Los cuadraditos se achican si no entra todo: el S10e es más angosto que el emulador.
        val fixed = FLAME + FLAME_GAP + COUNT + GAP * 6 + BUTTON_GAP + BUTTON
        val narrowest = fixed + MIN_CELL * 7
        if (maxWidth >= narrowest) {
            HabitRows(plan, marks, today, ((maxWidth - fixed) / 7).coerceIn(MIN_CELL, CELL), onToggleToday, onOpen, place)
        } else {
            // Ni con los cuadraditos más chicos: los hábitos más grandes que el
            // resto de Inicio, en una pantalla angosta. Se achica todo junto
            // hasta que entre, en vez de aplastar el botón de hoy.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density * (maxWidth / narrowest), density.fontScale)) {
                HabitRows(plan, marks, today, MIN_CELL, onToggleToday, onOpen, place)
            }
        }
    }
}

@Composable
private fun HabitRows(
    plan: List<HabitPlan>,
    marks: Map<HabitKind, Set<LocalDate>>,
    today: LocalDate,
    cell: Dp,
    onToggleToday: (HabitKind) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier,
) {
    val days = Habits.lastDays(today)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(FLAME + FLAME_GAP + COUNT))
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                days.forEach { day ->
                    Text(
                        initial(day),
                        modifier = Modifier.width(cell),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        plan.forEach { item ->
            val kind = item.kind
            val done = marks[kind].orEmpty()
            // La cuenta es la de la semana de la racha, la misma del resumen.
            val streak = Habits.streak(item, done, today)
            val count = streak.weekCount
            val goal = streak.weekGoal
            Row(verticalAlignment = Alignment.CenterVertically) {
                StreakFlame(kind, streak)
                Spacer(Modifier.width(FLAME_GAP))
                Text(
                    "$count/$goal",
                    modifier = Modifier.width(COUNT),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (count >= goal) DONE else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier
                        .clearAndSetSemantics {
                            contentDescription = "${kind.label}, esta semana: $count de $goal. Ver el resumen"
                        }
                        .clickable(onClick = onOpen),
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                ) {
                    days.forEach { day -> Cell(done = day in done, today = day == today, size = cell) }
                }
                Spacer(Modifier.width(BUTTON_GAP))
                HabitButton(kind, doneToday = today in done, onToggle = { onToggleToday(kind) })
            }
        }
    }
}

/**
 * La racha: las semanas enteras que lleva cumpliendo la meta ([Habits.streak]
 * la cuenta por días), escritas adentro de un fuego que se pone más fuerte
 * con las semanas. Se prende desde el primer día; sin racha, la silueta gris
 * y sin número.
 */
@Composable
private fun StreakFlame(kind: HabitKind, streak: Habits.Streak) {
    // Las semanas cumplidas (lo pidió Marcos el 24/11): el fuego se prende el
    // día que empieza la racha, y el número aparece al cumplir la primera.
    val weeks = streak.weeks
    val color = flameColor(lit = streak.since != null, weeks = weeks)
    Box(
        Modifier
            .size(FLAME)
            .clearAndSetSemantics {
                contentDescription = "Racha de ${kind.label}: $weeks ${if (weeks == 1) "semana" else "semanas"}"
            },
        contentAlignment = Alignment.Center,
    ) {
        Flame(color, Modifier.matchParentSize())
        if (weeks > 0) {
            Text(
                "$weeks",
                // En la panza del fuego, que está más abajo que el centro.
                modifier = Modifier.offset(y = FLAME * 0.18f),
                // Negro sobre los colores claros, blanco sobre la brasa: el que más contrasta.
                color = if (color.luminance() >= 0.18f) Color.Black else Color.White,
                style = if (weeks < 100) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Entre los colores de [FLAME_STOPS], según las semanas cumplidas; sin racha, el gris de los bordes. */
private fun flameColor(lit: Boolean, weeks: Int): Color {
    if (!lit) return OUTLINE
    val upper = FLAME_STOPS.indexOfFirst { it.first >= weeks }
    if (upper == -1) return FLAME_STOPS.last().second
    if (upper == 0) return FLAME_STOPS.first().second
    val (fromWeeks, from) = FLAME_STOPS[upper - 1]
    val (toWeeks, to) = FLAME_STOPS[upper]
    return lerp(from, to, (weeks - fromWeeks).toFloat() / (toWeeks - fromWeeks))
}

/** El botón de hoy: vacío con el dibujo, o verde cuando hoy ya está marcado. */
@Composable
private fun HabitButton(kind: HabitKind, doneToday: Boolean, onToggle: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val background = if (doneToday) DONE else MaterialTheme.colorScheme.background
    Box(
        Modifier
            .size(BUTTON)
            .background(background, CircleShape)
            .border(1.dp, if (doneToday) DONE else OUTLINE, CircleShape)
            .toggleable(value = doneToday, role = Role.Checkbox) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle()
            }
            .semantics { contentDescription = kind.todayLabel },
        contentAlignment = Alignment.Center,
    ) {
        HabitGlyph(
            kind,
            color = if (doneToday) Color.Black else MaterialTheme.colorScheme.onSurface,
            background = background,
            modifier = Modifier.size(24.dp),
        )
    }
}

/**
 * El resumen, como el de GitHub: una columna por semana, de lunes a domingo,
 * desde la primera marca (hasta un año). Tocar un día lo marca o lo desmarca,
 * para el que se olvidó de marcarlo en Inicio.
 */
@Composable
fun HabitsScreen(
    plan: List<HabitPlan>,
    marks: Map<HabitKind, Set<LocalDate>>,
    today: LocalDate,
    onToggle: (HabitKind, LocalDate) -> Unit,
    onChoose: () -> Unit,
    onBack: () -> Unit,
) {
    FormScaffold(title = "Hábitos", onBack = onBack) {
        HintText("Tocá un día para marcarlo o desmarcarlo.")
        OutlinedButton(onClick = onChoose, modifier = Modifier.fillMaxWidth()) { Text("Elegir hábitos") }
        plan.forEach { item ->
            val (kind, perWeek) = item
            val done = marks[kind].orEmpty()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HabitGlyph(
                    kind,
                    color = MaterialTheme.colorScheme.onSurface,
                    background = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(22.dp),
                )
                Text(kind.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    "$perWeek por semana",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val streak = Habits.streak(item, done, today)
            val weekStart = streak.weekStart
            // Una meta más alta a mitad de semana rige desde la siguiente: que se entienda.
            val later = if (streak.weekGoal < perWeek) " (la de $perWeek, desde la próxima)" else ""
            val weeks = streak.weeks
            // «Racha: 2 semanas (16 días, desde el 9 de noviembre)»: el fuego
            // dice las semanas, y acá también los días y desde cuándo.
            val since = streak.since?.let {
                " (${streak.days} ${if (streak.days == 1) "día" else "días"}, desde el ${it.dayOfMonth} de " +
                    "${it.month.getDisplayName(TextStyle.FULL, SPANISH)})"
            }.orEmpty()
            HintText(
                "Esta semana: ${streak.weekCount} de ${streak.weekGoal}$later · Racha: $weeks ${if (weeks == 1) "semana" else "semanas"}$since · " +
                    "Días en total: ${done.count { !it.isAfter(today) }}",
            )
            Graph(kind, done, today, weekStart, onToggle)
            Spacer(Modifier.width(8.dp))
        }
    }
}

/**
 * Qué hábitos van en Inicio (hasta [Habits.MAX_ON_HOME]) y cuántas veces por
 * semana cada uno. Sin contraseña, como marcarlos: no afloja nada. Sacar uno
 * no borra sus días.
 */
@Composable
fun HabitsPickerScreen(
    plan: List<HabitPlan>,
    onChange: (List<HabitPlan>) -> Unit,
    onBack: () -> Unit,
) {
    var message by remember { mutableStateOf<String?>(null) }

    fun toggle(kind: HabitKind) {
        val chosen = plan.any { it.kind == kind }
        message = when {
            chosen && plan.size == 1 -> "Tiene que quedar al menos uno."
            !chosen && plan.size >= Habits.MAX_ON_HOME ->
                "Ya hay ${Habits.MAX_ON_HOME} en Inicio: sacá uno para sumar otro."
            else -> null
        }
        if (message != null) return
        onChange(if (chosen) plan.filterNot { it.kind == kind } else plan + HabitPlan(kind, kind.defaultPerWeek))
    }

    fun step(kind: HabitKind, delta: Int) {
        onChange(plan.map { if (it.kind == kind) it.copy(perWeek = (it.perWeek + delta).coerceIn(1, 7)) else it })
    }

    FormScaffold(title = "Elegir hábitos", onBack = onBack) {
        HintText(
            "Hasta ${Habits.MAX_ON_HOME} en Inicio. Tocá uno para sumarlo o sacarlo, y con − y + " +
                "elegí cuántas veces por semana.",
        )
        message?.let { ErrorText(it) }
        HabitKind.entries.forEach { kind ->
            val chosen = plan.firstOrNull { it.kind == kind }
            Row(
                Modifier
                    .fillMaxWidth()
                    .toggleable(value = chosen != null, role = Role.Checkbox) { toggle(kind) }
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Cell(done = chosen != null, today = false, size = 20.dp)
                HabitGlyph(
                    kind,
                    color = MaterialTheme.colorScheme.onSurface,
                    background = MaterialTheme.colorScheme.background,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    kind.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (chosen != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            if (chosen != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { step(kind, -1) },
                        enabled = chosen.perWeek > 1,
                        modifier = Modifier.semantics { contentDescription = "Menos veces: ${kind.label}" },
                    ) { Text("−", style = MaterialTheme.typography.titleLarge) }
                    Text("${chosen.perWeek} por semana", style = MaterialTheme.typography.bodyLarge)
                    TextButton(
                        onClick = { step(kind, +1) },
                        enabled = chosen.perWeek < 7,
                        modifier = Modifier.semantics { contentDescription = "Más veces: ${kind.label}" },
                    ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                }
            }
        }
    }
}

@Composable
private fun Graph(
    kind: HabitKind,
    done: Set<LocalDate>,
    today: LocalDate,
    /** Donde empieza la semana de ahora ([Habits.Streak.weekStart]): esa celda lleva la marca. */
    weekStart: LocalDate,
    onToggle: (HabitKind, LocalDate) -> Unit,
) {
    val cell = 15.dp
    val gap = 3.dp
    val labels = 16.dp
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fit = ((maxWidth - labels) / (cell + gap)).toInt().coerceAtLeast(4)
        val lastMonday = Habits.weekStart(today)
        val first = done.filter { !it.isAfter(today) }.minOrNull()
        val since = first?.let { ChronoUnit.WEEKS.between(Habits.weekStart(it), lastMonday).toInt() + 1 } ?: 0
        val weeks = maxOf(fit, since).coerceAtMost(53)
        val firstMonday = lastMonday.minusWeeks((weeks - 1).toLong())
        val scroll = rememberScrollState()
        // Arranca mostrando lo último, como GitHub.
        LaunchedEffect(weeks) { scroll.scrollTo(scroll.maxValue) }
        Row {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Spacer(Modifier.size(labels, 14.dp))
                for (day in 0..6) {
                    Text(
                        // Como GitHub, sólo algunos días: lunes, miércoles y viernes.
                        if (day % 2 == 0 && day < 6) "LMXJVSD"[day].toString() else "",
                        modifier = Modifier.size(labels, cell),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(Modifier.horizontalScroll(scroll), verticalArrangement = Arrangement.spacedBy(gap)) {
                Box(Modifier.size(width = (cell + gap) * weeks, height = 14.dp)) {
                    for (w in 0 until weeks) {
                        val monday = firstMonday.plusWeeks(w.toLong())
                        // Cada mes donde empieza. El de la primera columna, sólo si
                        // le queda lugar antes del siguiente (si no, se pisan).
                        val starts = if (w == 0) {
                            firstMonday.plusWeeks(2).month == firstMonday.month
                        } else {
                            monday.month != monday.minusWeeks(1).month
                        }
                        if (starts) {
                            Text(
                                monday.month.getDisplayName(TextStyle.SHORT, SPANISH).trimEnd('.'),
                                modifier = Modifier.offset(x = (cell + gap) * w),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Box {
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                for (day in 0..6) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (w in 0 until weeks) {
                            val date = firstMonday.plusWeeks(w.toLong()).plusDays(day.toLong())
                            if (date.isAfter(today)) {
                                Spacer(Modifier.size(cell))
                            } else {
                                val marked = date in done
                                Cell(
                                    done = marked,
                                    today = date == today,
                                    size = cell,
                                    modifier = Modifier
                                        .then(
                                            if (date == weekStart) {
                                                Modifier.weekStartMark(gap, continues = day < 6 && date != today)
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .semantics {
                                            contentDescription =
                                                "${kind.label}, ${date.format(DAY)}: ${if (marked) "sí" else "no"}"
                                        }
                                        .clickable { onToggle(kind, date) },
                                )
                            }
                        }
                    }
                }
                }
                }
            }
        }
    }
}

/** La marca del primer día de la semana de ahora: el ámbar del logo. */
private val WEEK_MARK = Color(0xFFFFA21A)

/**
 * La marca del primer día de la semana de ahora (lo pidió Marcos el 26/11,
 * con un dibujo): un arco abierto abajo, arriba y a los costados de la celda,
 * en medio del espacio entre celdas para no tocar ninguna. Si la semana sigue
 * en la celda de abajo, los costados bajan hasta la mitad de esa y se
 * desvanecen; si no, cierran con la celda. La dibuja la celda misma, así
 * queda alineada.
 */
private fun Modifier.weekStartMark(gap: Dp, continues: Boolean): Modifier = drawWithContent {
    drawContent()
    val stroke = 1.5.dp.toPx()
    val pad = gap.toPx() / 2
    val left = -pad
    val right = size.width + pad
    val top = -pad
    val bottom = if (continues) size.height + gap.toPx() + size.height / 2 else size.height
    val radius = 3.dp.toPx()
    val path = Path().apply {
        moveTo(left, bottom)
        lineTo(left, top + radius)
        quadraticTo(left, top, left + radius, top)
        lineTo(right - radius, top)
        quadraticTo(right, top, right, top + radius)
        lineTo(right, bottom)
    }
    val brush = if (continues) {
        Brush.verticalGradient(
            0f to WEEK_MARK,
            (size.height / (bottom - top)) to WEEK_MARK,
            1f to WEEK_MARK.copy(alpha = 0f),
            startY = top,
            endY = bottom,
        )
    } else {
        SolidColor(WEEK_MARK)
    }
    drawPath(path, brush, style = Stroke(width = stroke, cap = StrokeCap.Round))
}

@Composable
private fun Cell(done: Boolean, today: Boolean, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size / 6)
    Box(
        modifier
            .size(size)
            .background(if (done) DONE else EMPTY, shape)
            .border(if (today) 1.5.dp else 0.5.dp, if (today) MaterialTheme.colorScheme.onSurface else OUTLINE, shape),
    )
}

// L M X J V S D, como en los calendarios en castellano.
private fun initial(day: LocalDate): String = "LMXJVSD"[day.dayOfWeek.value - 1].toString()

private val SPANISH = Locale.forLanguageTag("es-AR")
private val DAY = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", SPANISH)
