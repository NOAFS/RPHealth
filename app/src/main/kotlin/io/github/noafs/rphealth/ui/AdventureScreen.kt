package io.github.noafs.rphealth.ui

import io.github.noafs.rphealth.language
import io.github.noafs.rphealth.tr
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
import androidx.compose.runtime.derivedStateOf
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
import io.github.noafs.rphealth.GameViewModel
import io.github.noafs.rphealth.core.Advice
import io.github.noafs.rphealth.core.DayLedger
import io.github.noafs.rphealth.core.Engine
import io.github.noafs.rphealth.core.GameState
import io.github.noafs.rphealth.core.HeroStatus
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.core.Mission
import java.time.LocalDate
import io.github.noafs.rphealth.core.Progress
import io.github.noafs.rphealth.data.Absence
import io.github.noafs.rphealth.data.HealthStatus
import io.github.noafs.rphealth.data.Save
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

fun number(v: Number): String = language.number(v)

@Composable
fun AdventureScreen(model: GameViewModel, save: Save, s: GameState, modifier: Modifier, openChronicle: () -> Unit, openGrowth: () -> Unit) {
    val engine = model.engine
    val absence by model.absence.collectAsStateWithLifecycle()
    val status by model.healthStatus.collectAsStateWithLifecycle()
    val healthError by model.healthError.collectAsStateWithLifecycle()
    val round by model.meditation.round.collectAsStateWithLifecycle()
    round?.let { return CalmScreen(model, s, it, modifier) }
    val battle = rememberBattle(model, s)
    AdventureScene(engine, s, battle.playback)
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MeditationCard(model, s)
        FightCard(model, s, battle)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(engine.zoneName(s.stage), style = MaterialTheme.typography.titleMedium)
            Trail(engine, s)
        }
        absence?.let { AbsenceCard(it, model::dismissAbsence) }
        if (!save.madeUpHealth && status != null && status != HealthStatus.READY) HealthCard(status!!, model::refreshSoon)
        if (healthError) Card(tr("No se han podido leer tus datos", "Your data couldn't be read")) { Body(tr("${s.heroName} espera. Se volverá a intentar en un par de minutos y no se perderá nada.", "Your hero is waiting. The game will try again in a couple of minutes and nothing will be lost.")) }
        NowCard(engine, s)
        TodayCard(engine, s, s.days[model.today()] ?: DayLedger(), model.today())
        Card(tr("Últimas noticias", "Latest news")) {
            s.chronicle.sortedByDescending { it.time }.take(3).forEach { EventRow(it) }
            LinkButton(tr("Leer la crónica", "Read the log"), openChronicle)
            LinkButton(tr("Ver su evolución", "See their progress"), openGrowth)
        }
    }
}

/** Las diez etapas de la zona. Los puntos de control llevan bandera y la última es el jefe. */
@Composable
private fun Trail(engine: Engine, s: GameState) {
    val rules = engine.content.rules
    val step = s.stage % rules.stagesPerZone
    val text = tr("Etapa ${step + 1} de ${rules.stagesPerZone}", "Stage ${step + 1} of ${rules.stagesPerZone}")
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
    Muted(tr("$text${if (place.isBoss) ", el jefe de la zona" else ""}. Punto de control: ${if (back == 0) "aquí mismo" else "$back ${if (back == 1) "etapa" else "etapas"} atrás"}.", "$text${if (place.isBoss) ", the zone boss" else ""}. Checkpoint: ${if (back == 0) "right here" else "$back ${if (back == 1) "stage" else "stages"} back"}."))
}

/** Las barras y el resultado del último combate. */
@Composable
private fun FightCard(model: GameViewModel, s: GameState, battle: Battle) {
    val engine = model.engine
    Card {
        BattleBars(engine, s, battle.playback)
        val playback = battle.playback
        val isSipping by remember(playback) { derivedStateOf { playback?.isSipping == true } }
        val isRecovering by remember(playback) { derivedStateOf { playback?.isRecovering == true } }
        if (isRecovering && playback?.heals == true) Muted(tr("Se cura mientras camina.", "Healing on the way."))
        when {
            isSipping -> Muted(tr("Se bebe una poción antes de pelear.", "Drinking a potion before the fight."))
            playback != null && !isRecovering -> Muted(tr("Viendo el último combate.", "Watching the last fight."))
            s.status == HeroStatus.FIGHTING -> {
                val left = ((s.lastTick - model.now()) / 60_000).toInt() + engine.content.rules.minutesPerFight
                val monster = engine.monsterAt(s.stage).name
                Muted(if (left <= 1) tr("De camino. Está a punto de encontrarse con: $monster.", "On the road. About to meet: $monster.") else tr("De camino. En $left minutos le espera: $monster.", "On the road. In $left minutes, up next: $monster."))
            }
        }
        if (battle.playback == null) {
            s.fights.lastOrNull()?.let { Body(tr("Último combate: ", "Last fight: ") + engine.fightText(s, it)) }
            if (s.replay != null && LocalAnimations.current) LinkButton(tr("Ver el último combate", "Watch the last fight"), battle.again)
        }
    }
}

@Composable
private fun NowCard(engine: Engine, s: GameState) {
    val chance = remember(s) { engine.winChance(s) }
    val advice = remember(s) { engine.coach.advice(s) }
    val monster = engine.monsterAt(s.stage).name
    val hero = s.heroName
    Card(
        when (s.status) {
            HeroStatus.FIGHTING -> tr("Le espera: $monster", "Up next: $monster")
            HeroStatus.RESTING -> tr("$hero recupera fuerzas", "$hero is recovering")
            HeroStatus.CAMPING -> tr("$hero ha acampado", "$hero has made camp")
        },
    ) {
        if (s.status == HeroStatus.FIGHTING) {
            val style = engine.monsterAt(s.stage).style
            val edge = engine.edge(s, engine.weaponFor(s, style), style)
            Muted(tr("Enemigo de ${style.label(language).lowercase()}. ", "${style.label(language).replaceFirstChar { it.uppercase() }} enemy. ") + if (edge > 1) tr("Llevas ventaja de estilo.", "You have the style advantage.") else if (edge < 1) tr("Tu estilo está en desventaja.", "Your style is at a disadvantage.") else tr("Estilos igualados.", "Styles are even."))
        }
        advice?.let { Muted(adviceText(it, hero, engine.coach.stuckDays(s))) }
        when (s.status) {
            HeroStatus.FIGHTING -> Body(
                when {
                    chance >= 0.85 -> tr("Lo tiene controlado.", "Under control.")
                    chance >= 0.5 -> tr("Va a estar reñido.", "It will be close.")
                    chance >= 0.15 -> tr("Lo tiene difícil.", "It looks hard.")
                    else -> tr("Ahora mismo es demasiado para su nivel. Necesita que le ayudes a hacerse más fuerte.", "Too much for their level right now. They need your help to get stronger.")
                } + tr(" Gana unas ${(chance * 10).roundToInt()} de cada 10 veces.", " Wins about ${(chance * 10).roundToInt()} out of 10 times."),
            )
            HeroStatus.RESTING -> Body(tr("Vuelve al camino en ${s.restTicks * engine.content.rules.minutesPerFight} minutos.", "Back on the road in ${s.restTicks * engine.content.rules.minutesPerFight} minutes."))
            HeroStatus.CAMPING -> Body(tr("Se ha quedado sin energía. Tus pasos la recargan, y cada día trae un poco.", "Out of energy. Your steps recharge it, and every day brings a little."))
        }
        engine.relics.curses(s).forEach { c -> Text(tr("Maldición: ", "Curse: ") + "${c.label(language)}. ${c.text(language)}", style = MaterialTheme.typography.bodyMedium, color = Palette.clay) }
        val cap = engine.energyCap
        val fights = floor(s.energy / engine.energyPerFight(s)).toInt()
        Bar(tr("Energía", "Energy"), "${number(s.energy)} / ${number(cap)}", s.energy / cap, Palette.ochre, when (fights) { 0 -> tr("No da para otro combate.", "Not enough for another fight."); 1 -> tr("Da para 1 combate.", "Enough for 1 fight."); else -> tr("Da para $fights combates.", "Enough for $fights fights.") })
        Muted(tr("Provisiones: ${number(s.provisions)} de ${engine.provisionsMax(s)}. Come una, de ${number(engine.content.rules.provisionEnergy)} de energía, antes de tener que acampar.", "Provisions: ${number(s.provisions)} of ${engine.provisionsMax(s)}. Eats one, worth ${number(engine.content.rules.provisionEnergy)} energy, before having to camp."))
        if (s.potions > 0) Muted(tr("Pociones: ${s.potions}. Bebe una si va a pelear con poca vida.", "Potions: ${s.potions}. Drinks one before fighting badly hurt."))
        if (engine.content.hero(s.heroId).rare.isNotEmpty()) Muted(tr("Flechas especiales: ${rareText(engine, s)}.", "Special arrows: ${rareText(engine, s)}."))
        Muted(tr("${number(s.gold)} de oro, ${number(s.iron)} de hierro. Se gastan solos en la forja.", "${number(s.gold)} gold, ${number(s.iron)} iron. Spent on forging automatically."))
    }
}

/** «le quedan 4 hoy», las perforantes y las de fuego. */
fun rareText(engine: Engine, s: GameState): String = when (val left = engine.rareLeft(s)) {
    Int.MAX_VALUE -> tr("sin límite, se las hace el Artesano", "no limit, the Artisan makes them")
    0 -> tr("hoy no le quedan", "none left today")
    1 -> tr("le queda 1 hoy", "1 left today")
    else -> tr("le quedan $left hoy", "$left left today")
}

private fun adviceText(advice: Advice, hero: String, days: Int): String = tr("Lleva $days días sin llegar más lejos. ", "No further for $days days. ") + when (advice) {
    Advice.WALK -> tr("Lo que más le ayudaría es que andes: sin tus pasos apenas tiene energía para pelear.", "Walking would help most: without your steps there is barely any energy to fight.")
    Advice.EXERCISE -> tr("Le falta fuerza: con dos o tres ratos de ejercicio esta semana, $hero tendría más opciones.", "More strength is needed: with two or three workouts this week, $hero would have a better chance.")
    Advice.RUN -> tr("Le falta agilidad: con dos o tres carreras esta semana, $hero tendría más opciones.", "More agility is needed: with two or three runs this week, $hero would have a better chance.")
    Advice.CALM -> tr("Le falta inteligencia: con dos o tres ratos de meditación esta semana, $hero tendría más opciones.", "More intelligence is needed: with two or three meditations this week, $hero would have a better chance.")
    Advice.SLEEP -> tr("Lo que más le ayudaría es que duermas mejor: con el sueño de hoy no tiene toda su vida.", "Better sleep would help most: with today's sleep they don't have all their health.")
}

@Composable
private fun TodayCard(engine: Engine, s: GameState, day: DayLedger, date: String) {
    val stats = engine.stats
    fun metric(m: Metric) = day.metrics[m] ?: 0.0
    Card(tr("Hoy", "Today")) {
        val sleep = metric(Metric.SLEEP_MIN)
        val life = stats.life(s, sleep)
        val share = "${(life * 100).roundToInt()}$percentSign"
        Bar(tr("Sueño", "Sleep"), sleepText(sleep), if (sleep > 0) life else 0.0, Palette.sky, if (sleep > 0) tr("Hoy tiene el $share de su vida.", "Today they have $share of their health.") else tr("Hasta que llegue, vale lo de anoche. Sin datos, tiene el $share de su vida.", "Until it arrives, last night's counts. With no data, they have $share of their health."))
        val energy = stats.stepEnergy(day.metrics)
        Bar(tr("Pasos", "Steps"), number(metric(Metric.STEPS)), energy / stats.stepEnergyMax, Palette.moss, tr("+${number(energy)} de ${number(stats.stepEnergyMax)} de energía", "+${number(energy)} of ${number(stats.stepEnergyMax)} energy"))
        val trained = day.attributePoints.filterValues { it >= 1 }.keys.joinToString(tr(" y ", " and ")) { it.label(language).lowercase() }
        if (trained.isNotEmpty()) Muted(tr("Lo que has entrenado hoy sube tu $trained, para siempre.", "What you trained today raises your $trained, for good."))
        // Otro guiño, solo para el Umbrío.
        val isUmbral = engine.stats.calling(s).id == "umbrio"
        Text(if (isUmbral) tr("Retos para dejar de ser débil", "Challenges to stop being weak") else tr("Retos", "Challenges"), style = MaterialTheme.typography.titleMedium)
        Muted(tr("Se cobran solos al cumplirlos.", "Rewards are collected automatically."))
        val today = LocalDate.parse(date)
        engine.missionsFor(s, today).forEach { MissionRow(it, it.id in day.missionsDone, engine.missions.progress(s, it, today)) }
    }
}

private fun sleepText(minutes: Double): String = if (minutes < 1) tr("Sin datos", "No data") else "${(minutes / 60).toInt()} h ${(minutes % 60).toInt()} min"

@Composable
private fun MissionRow(m: Mission, done: Boolean, p: Progress) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Body(m.text.replaceFirstChar { it.uppercase() }, Modifier.weight(1f).padding(end = 12.dp))
        Text(
            if (done) tr("Hecho", "Done") else if (p.target <= 0) tr("Pendiente", "To do") else "${number(min(p.now, p.target))} / ${number(p.target)}${if (m.metric == Metric.SLEEP_MIN) " min" else ""}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) Palette.moss else Palette.muted,
        )
    }
}

@Composable
private fun AbsenceCard(a: Absence, dismiss: () -> Unit) {
    fun plural(n: Int, one: String, many: String) = "${number(n)} ${if (n == 1) one else many}"
    Card(tr("Mientras no estabas", "While you were away")) {
        val parts = buildList {
            add(plural(a.victories, tr("combate ganado", "fight won"), tr("combates ganados", "fights won")))
            if (a.defeats > 0) add(plural(a.defeats, tr("derrota", "defeat"), tr("derrotas", "defeats")))
            if (a.stages > 0) add(plural(a.stages, tr("etapa nueva", "new stage"), tr("etapas nuevas", "new stages")))
            if (a.buildings > 0) add(plural(a.buildings, tr("mejora en el poblado", "village upgrade"), tr("mejoras en el poblado", "village upgrades")))
        }
        val time = if (a.hours >= 48) tr("${a.hours / 24} días", "${a.hours / 24} days") else tr("${a.hours} horas", "${a.hours} hours")
        Body(tr("En $time: ${parts.joinToString(", ")}.", "In $time: ${parts.joinToString(", ")}."))
        LinkButton(tr("Entendido", "Got it"), dismiss)
    }
}
