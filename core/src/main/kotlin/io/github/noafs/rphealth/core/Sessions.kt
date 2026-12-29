package io.github.noafs.rphealth.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Session(val metric: Metric, val start: Instant, val end: Instant)

/**
 * Suma minutos por día. Los tramos que se pisan cuentan una vez, porque es normal que el reloj y el teléfono
 * registren el mismo entrenamiento. Lo que ya cuenta como correr o como ejercicio no cuenta además como meditación. El sueño cuenta para el día en que te despiertas; lo demás, para el día en que empieza.
 */
fun minutesPerDay(sessions: List<Session>, zone: ZoneId): Map<LocalDate, Map<Metric, Double>> =
    sessions.filter { it.end.isAfter(it.start) }
        .groupBy { (if (it.metric == Metric.SLEEP_MIN) it.end else it.start).atZone(zone).toLocalDate() }
        .mapValues { (_, day) ->
            val active = day.filter { it.metric == Metric.RUN_MIN || it.metric == Metric.EXERCISE_MIN }
            day.groupBy { it.metric }.mapValues { (metric, list) ->
                if (metric == Metric.CALM_MIN) minutes(list + active) - minutes(active) else minutes(list)
            }
        }

private fun minutes(sessions: List<Session>): Double {
    var total = Duration.ZERO
    var covered = Instant.MIN
    for (s in sessions.sortedBy { it.start }) {
        val from = maxOf(s.start, covered)
        if (s.end.isAfter(from)) {
            total += Duration.between(from, s.end)
            covered = s.end
        }
    }
    return total.seconds / 60.0
}
