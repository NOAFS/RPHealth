package io.github.noafs.andanza.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.noafs.andanza.GameViewModel
import io.github.noafs.andanza.core.DayLedger
import io.github.noafs.andanza.core.Engine
import io.github.noafs.andanza.core.GameState
import io.github.noafs.andanza.core.HeroStatus
import io.github.noafs.andanza.core.Metric
import io.github.noafs.andanza.core.Mission
import io.github.noafs.andanza.data.Absence
import io.github.noafs.andanza.data.HealthStatus
import io.github.noafs.andanza.data.Save
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

fun number(v: Number): String = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-ES")).format(floor(v.toDouble()))

@Composable
fun AdventureScreen(model: GameViewModel, save: Save, s: GameState, modifier: Modifier, openChronicle: () -> Unit) {
    val engine = model.engine
    val absence by model.absence.collectAsStateWithLifecycle()
    val status by model.healthStatus.collectAsStateWithLifecycle()
    val healthError by model.healthError.collectAsStateWithLifecycle()
    AdventureScene(engine, s)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(engine.zoneName(s.stage), style = MaterialTheme.typography.titleMedium)
            Trail(engine, s)
        }
        absence?.let { AbsenceCard(it, model::dismissAbsence) }
        if (!save.madeUpHealth && status != null && status != HealthStatus.READY) HealthCard(status!!, model::refreshSoon)
        if (healthError) Card("No se han podido leer tus datos") { Body("El héroe espera. Se volverá a intentar en un par de minutos y no se perderá nada.") }
        NowCard(engine, s)
        TodayCard(engine, s, s.days[model.today()] ?: DayLedger(), model.today())
        Card("Últimas noticias") {
            s.chronicle.sortedByDescending { it.time }.take(3).forEach { EventRow(it) }
            LinkButton("Leer la crónica", openChronicle)
        }
    }
}

/** Las diez etapas de la zona. Los puntos de control llevan bandera y la última es el jefe. */
@Composable
private fun Trail(engine: Engine, s: GameState) {
    val rules = engine.content.rules
    val step = s.stage % rules.stagesPerZone
    val text = "Etapa ${step + 1} de ${rules.stagesPerZone}"
    Canvas(Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = text }) {
        val gap = size.width / rules.stagesPerZone
        val y = size.height * 0.7f
        drawRect(Palette.cardHigh, Offset(gap / 2, y - 1.dp.toPx()), Size(size.width - gap, 2.dp.toPx()))
        for (i in 0 until rules.stagesPerZone) {
            val cx = gap * (i + 0.5f)
            val boss = i == rules.stagesPerZone - 1
            val r = (if (boss) 7 else if (i == step) 6 else 4).dp.toPx()
            val color = when {
                i == step -> Palette.ochre
                i < step -> Palette.moss
                boss -> Palette.clay
                else -> Palette.muted
            }
            drawRect(color, Offset(cx - r, y - r), Size(r * 2, r * 2))
            if (i % rules.checkpointEvery == 0) {
                val pole = y - 18.dp.toPx()
                drawRect(Palette.parchment, Offset(cx, pole), Size(1.5.dp.toPx(), 14.dp.toPx()))
                drawRect(Palette.parchment, Offset(cx, pole), Size(8.dp.toPx(), 5.dp.toPx()))
            }
        }
    }
    val place = engine.place(s.stage)
    val back = s.stage - s.checkpoint
    Muted("$text${if (place.isBoss) ", el jefe de la zona" else ""}. Punto de control: ${if (back == 0) "aquí mismo" else "$back ${if (back == 1) "etapa" else "etapas"} atrás"}.")
}

@Composable
private fun NowCard(engine: Engine, s: GameState) {
    val fighter = remember(s) { engine.heroFighter(s) }
    val chance = remember(s) { engine.winChance(s) }
    val monster = engine.monsterAt(s.stage).name
    val hero = engine.content.hero(s.heroId).name
    Card(
        when (s.status) {
            HeroStatus.FIGHTING -> "Frente a: $monster"
            HeroStatus.RESTING -> "$hero recupera fuerzas"
            HeroStatus.CAMPING -> "$hero ha acampado"
        },
    ) {
        if (s.status == HeroStatus.FIGHTING) {
            val style = engine.monsterAt(s.stage).style
            val edge = engine.edge(s, engine.weaponFor(s, style), style)
            Muted("Enemigo de ${style.label.lowercase()}. " + if (edge > 1) "Llevas ventaja de estilo." else if (edge < 1) "Tu estilo está en desventaja." else "Estilos igualados.")
        }
        when (s.status) {
            HeroStatus.FIGHTING -> Body(
                when {
                    chance >= 0.85 -> "Lo tiene controlado."
                    chance >= 0.5 -> "Va a estar reñido."
                    chance >= 0.15 -> "Lo tiene difícil."
                    else -> "Ahora mismo es demasiado para su nivel. Volverá más fuerte."
                } + " Gana unas ${(chance * 10).roundToInt()} de cada 10 veces.",
            )
            HeroStatus.RESTING -> Body("Vuelve al camino en ${s.restTicks * engine.content.rules.minutesPerFight} minutos.")
            HeroStatus.CAMPING -> Body("Se ha quedado sin energía. Dormir y moverte la recargan, y cada día trae un poco.")
        }
        if (s.status != HeroStatus.RESTING) {
            Bar("Vida", "${number(fighter.maxHp * s.hpFraction)} / ${number(fighter.maxHp)}", s.hpFraction, Palette.clay)
        }
        val cap = engine.energyCap(s)
        val fights = floor(s.energy / engine.energyPerFight(s)).toInt()
        Bar("Energía", "${number(s.energy)} / ${number(cap)}", s.energy / cap, Palette.ochre, when (fights) { 0 -> "No da para otro combate."; 1 -> "Da para 1 combate."; else -> "Da para $fights combates." })
        Muted("Provisiones: ${number(s.provisions)} de ${engine.provisionsMax(s)}. Come una, de ${number(engine.content.rules.provisionEnergy)} de energía, antes de tener que acampar.")
        Muted("${number(s.gold)} de oro, ${number(s.iron)} de hierro. Se gastan solos en la forja.")
    }
}

@Composable
private fun TodayCard(engine: Engine, s: GameState, day: DayLedger, date: String) {
    val upkeep = engine.upkeepEnergy(day.metrics)
    fun metric(m: Metric) = day.metrics[m] ?: 0.0
    Card("Hoy") {
        val rest = engine.upkeepMax(Engine.REST_GROUP)
        val move = engine.upkeepMax(Engine.ACTIVITY_GROUP)
        Bar("Descanso", sleepText(metric(Metric.SLEEP_MIN)), (upkeep[Engine.REST_GROUP] ?: 0.0) / rest, Palette.sky, "+${number(upkeep[Engine.REST_GROUP] ?: 0.0)} de ${number(rest)} de energía")
        Bar("Movimiento", "${number(metric(Metric.STEPS))} pasos", (upkeep[Engine.ACTIVITY_GROUP] ?: 0.0) / move, Palette.moss, "+${number(upkeep[Engine.ACTIVITY_GROUP] ?: 0.0)} de ${number(move)} de energía")
        val points = day.attributePoints.values.sum()
        if (points > 0) Muted("Hoy has ganado ${number(points)} puntos de atributo, para siempre.")
        Text("Encargos", style = MaterialTheme.typography.titleMedium)
        Muted("Se cobran solos al cumplirlos.")
        engine.missionsFor(date).forEach { MissionRow(it, it.id in day.missionsDone, metric(it.metric)) }
    }
}

private fun sleepText(minutes: Double): String = if (minutes < 1) "Sin datos" else "${(minutes / 60).toInt()} h ${(minutes % 60).toInt()} min"

@Composable
private fun MissionRow(m: Mission, done: Boolean, now: Double) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Body(m.text.replaceFirstChar { it.uppercase() }, Modifier.weight(1f).padding(end = 12.dp))
        Text(
            if (done) "Hecho" else "${number(min(now, m.target))} / ${number(m.target)}${if (m.metric == Metric.SLEEP_MIN) " min" else ""}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) Palette.moss else Palette.muted,
        )
    }
}

@Composable
private fun AbsenceCard(a: Absence, dismiss: () -> Unit) {
    fun plural(n: Int, one: String, many: String) = "${number(n)} ${if (n == 1) one else many}"
    Card("Mientras no estabas") {
        val parts = buildList {
            add(plural(a.victories, "combate ganado", "combates ganados"))
            if (a.defeats > 0) add(plural(a.defeats, "derrota", "derrotas"))
            if (a.stages > 0) add(plural(a.stages, "etapa nueva", "etapas nuevas"))
            if (a.buildings > 0) add(plural(a.buildings, "mejora en el poblado", "mejoras en el poblado"))
        }
        val time = if (a.hours >= 48) "${a.hours / 24} días" else "${a.hours} horas"
        Body("En $time: ${parts.joinToString(", ")}.")
        LinkButton("Entendido", dismiss)
    }
}
