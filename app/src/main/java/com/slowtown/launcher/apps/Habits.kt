package com.slowtown.launcher.apps

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Los hábitos que se pueden sostener desde Inicio, cada uno con su dibujo
 * ([com.slowtown.launcher.ui.HabitGlyph]) y las veces por semana que se
 * proponen de entrada. La clave no cambia nunca: con ella se guardan los días.
 *
 * @param todayLabel lo que dice el botón de hoy (lectores de pantalla y pruebas).
 */
enum class HabitKind(val key: String, val label: String, val todayLabel: String, val defaultPerWeek: Int) {
    MEDITATE("meditar", "Meditar", "Meditación de hoy", 2),
    EXERCISE("ejercicio", "Ejercicio", "Ejercicio de hoy", 3),
    READ("leer", "Leer", "Lectura de hoy", 5),
    WALK("caminar", "Caminar", "Caminata de hoy", 4),
    BIKE("bici", "Bici", "Bici de hoy", 2),
    SWIM("nadar", "Nadar", "Natación de hoy", 2),
    YOGA("yoga", "Yoga", "Yoga de hoy", 2),
    WATER("agua", "Tomar agua", "Agua de hoy", 7),
    SLEEP("dormir", "Dormir temprano", "Dormir temprano hoy", 5),
    WRITE("escribir", "Escribir", "Escritura de hoy", 3),
    LANGUAGES("idiomas", "Idiomas", "Idiomas de hoy", 3),
    MUSIC("instrumento", "Tocar un instrumento", "Instrumento de hoy", 3),
    EAT_WELL("comer", "Comer sano", "Comida sana de hoy", 5),
    GRATITUDE("gratitud", "Gratitud", "Gratitud de hoy", 7),
    ;

    companion object {
        fun fromKey(key: String): HabitKind? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Un hábito elegido para Inicio, con cuántas veces por semana se propone, y
 * las metas que tuvo antes ([goals], de la más vieja a la de ahora): cada
 * semana se juzga con la meta que regía entonces, así subir la meta no rompe
 * la racha (lo pidió Marcos el 2/12).
 */
data class HabitPlan(val kind: HabitKind, val perWeek: Int, val goals: List<Habits.Goal> = emptyList())

object Habits {

    /** Los que entran en Inicio sin que deje de ser Inicio. */
    const val MAX_ON_HOME = 4

    /** Lo que viene puesto: lo que Marcos se propuso al empezar. */
    val DEFAULT_PLAN = listOf(HabitPlan(HabitKind.MEDITATE, 2), HabitPlan(HabitKind.EXERCISE, 3))

    /** Los últimos [count] días, del más viejo a hoy: hoy queda a la derecha, como en GitHub. */
    fun lastDays(today: LocalDate, count: Int = 7): List<LocalDate> =
        (count - 1 downTo 0).map { today.minusDays(it.toLong()) }

    /** El lunes de la semana de [date]. */
    fun weekStart(date: LocalDate): LocalDate = date.with(DayOfWeek.MONDAY)

    /** Una meta, en veces por semana, que rige desde [from] (incluido). */
    data class Goal(val from: LocalDate, val perWeek: Int)

    /** Desde siempre: la meta de antes de que se guardaran los cambios. */
    // LocalDate.EPOCH recién existe en Android 13 (API 33): en el S10e, con 12, se cerraba.
    val SINCE_EVER: LocalDate = LocalDate.of(1970, 1, 1)

    /** La meta de [plan] el día [date]: la última que empezó hasta ese día. */
    fun goalOn(plan: HabitPlan, date: LocalDate): Int =
        plan.goals.lastOrNull { !it.from.isAfter(date) }?.perWeek ?: plan.goals.firstOrNull()?.perWeek ?: plan.perWeek

    /**
     * La racha de un hábito y la semana de ahora.
     *
     * @param since el día que empezó; null sin racha.
     * @param days los días desde que empezó, hoy incluido.
     * @param weeks las semanas cumplidas, la de ahora incluida si ya llegó a la meta.
     * @param weekStart el primer día de la semana de ahora.
     * @param weekCount los días marcados en la semana de ahora, hasta hoy.
     * @param weekGoal la meta de la semana de ahora.
     */
    data class Streak(
        val since: LocalDate?,
        val days: Int,
        val weeks: Int,
        val weekStart: LocalDate,
        val weekCount: Int,
        val weekGoal: Int,
    )

    /**
     * La racha, en semanas de 7 días que empiezan el día que empezó la racha
     * (lo pidió Marcos el 24/11: que empiece el día que empezás y termine el
     * día que la perdés; y el 2/12, que cuente semanas cumplidas). Empieza el
     * primer día marcado; cada semana tiene que llegar a su meta, la menor de
     * las que rigieron en esa semana (subir la meta a mitad de semana no la
     * rompe); una semana suma apenas llega; y se pierde el día en que esa
     * semana ya no puede llegar, aunque se marquen todos los días que le
     * quedan (hoy cuenta como marcable). La siguiente empieza el primer día
     * marcado después. Sin racha, la semana de ahora es la de calendario.
     *
     * Antes miraba cada tramo de 7 días seguidos: un tramo entre dos semanas
     * cumplidas podía cortarla (con 5 por semana, a Marcos le quedaba en 2
     * semanas en vez de 5).
     */
    fun streak(plan: HabitPlan, days: Set<LocalDate>, today: LocalDate): Streak {
        val marked = days.filter { !it.isAfter(today) }.sorted()
        var start = marked.firstOrNull() ?: return noStreak(plan, days, today)
        while (true) {
            var blockStart = start
            var weeks = 0
            var broken: LocalDate? = null
            while (broken == null) {
                val blockEnd = blockStart.plusDays(6)
                val last = minOf(blockEnd, today)
                val goal = dates(blockStart, last).minOf { goalOn(plan, it) }
                var count = 0
                for (d in dates(blockStart, last)) {
                    if (d in days) count++
                    val markable = if (d == today && d !in days) 1 else 0
                    val left = (blockEnd.toEpochDay() - d.toEpochDay()).toInt()
                    if (count + markable + left < goal) {
                        broken = d
                        break
                    }
                }
                if (broken != null) break
                if (!blockEnd.isBefore(today)) {
                    if (count >= goal) weeks++
                    val length = (today.toEpochDay() - start.toEpochDay()).toInt() + 1
                    return Streak(start, length, weeks, blockStart, count, goal)
                }
                weeks++
                blockStart = blockEnd.plusDays(1)
            }
            start = marked.firstOrNull { it.isAfter(broken) } ?: return noStreak(plan, days, today)
        }
    }

    /** Sin racha: la semana de ahora es la de calendario, de lunes a hoy. */
    private fun noStreak(plan: HabitPlan, days: Set<LocalDate>, today: LocalDate): Streak {
        val monday = weekStart(today)
        return Streak(null, 0, 0, monday, dates(monday, today).count { it in days }, goalOn(plan, today))
    }

    private fun dates(from: LocalDate, to: LocalDate): Sequence<LocalDate> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }

    /**
     * Las metas de cada hábito, para guardar al cambiar el plan: si la de un
     * hábito cambió, rige desde hoy (si ya había cambiado hoy, la reemplaza).
     * Un hábito sin metas guardadas empieza con la menor entre la de entrada y
     * la elegida, desde siempre: de lo de antes no se sabe la meta, y con la
     * menor no se corta una racha que se venía cumpliendo.
     */
    fun withGoals(plan: List<HabitPlan>, stored: Map<String, List<Goal>>, today: LocalDate): List<HabitPlan> =
        plan.map { item ->
            var goals = stored[item.kind.key].orEmpty()
            if (goals.isEmpty()) goals = listOf(Goal(SINCE_EVER, minOf(item.kind.defaultPerWeek, item.perWeek)))
            if (goalOn(item.copy(goals = goals), today) != item.perWeek) {
                goals = goals.filter { it.from.isBefore(today) } + Goal(today, item.perWeek)
            }
            item.copy(goals = goals)
        }

    /** Como JSON: `{"meditar":[["1970-01-01",2],["2026-12-02",3]], …}`. */
    fun serializeGoals(goals: Map<String, List<Goal>>): String = JSONObject().apply {
        goals.forEach { (key, list) ->
            put(key, JSONArray().apply { list.forEach { put(JSONArray().put(it.from.toString()).put(it.perWeek)) } })
        }
    }.toString()

    fun parseGoals(json: String?): Map<String, List<Goal>> {
        val stored = json?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return emptyMap()
        return stored.keys().asSequence().associateWith { key ->
            val array = stored.optJSONArray(key) ?: JSONArray()
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONArray(i) ?: return@mapNotNull null
                val from = runCatching { LocalDate.parse(item.optString(0)) }.getOrNull() ?: return@mapNotNull null
                Goal(from, item.optInt(1, 1).coerceIn(1, 7))
            }.sortedBy { it.from }
        }
    }

    fun parse(stored: Set<String>): Set<LocalDate> =
        stored.mapNotNullTo(mutableSetOf()) { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** El plan como JSON, para las preferencias: `[{"key":"meditar","perWeek":2}, …]`. */
    fun serializePlan(plan: List<HabitPlan>): String = JSONArray().apply {
        plan.forEach { put(JSONObject().put("key", it.kind.key).put("perWeek", it.perWeek)) }
    }.toString()

    /** Lo que no se entiende (una clave vieja, un número raro) se descarta; si no queda nada, lo de entrada. */
    fun parsePlan(json: String?): List<HabitPlan> {
        if (json == null) return DEFAULT_PLAN
        val plan = runCatching {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { i ->
                val item = array.getJSONObject(i)
                val kind = HabitKind.fromKey(item.optString("key")) ?: return@mapNotNull null
                HabitPlan(kind, item.optInt("perWeek", kind.defaultPerWeek).coerceIn(1, 7))
            }.distinctBy { it.kind }.take(MAX_ON_HOME)
        }.getOrDefault(emptyList())
        return plan.ifEmpty { DEFAULT_PLAN }
    }
}
