package io.github.noafs.andanza.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.aggregate.AggregateMetric
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.FloorsClimbedRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.noafs.andanza.core.DayHealth
import io.github.noafs.andanza.core.Metric
import io.github.noafs.andanza.core.Session
import io.github.noafs.andanza.core.minutesPerDay
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.random.Random
import kotlin.reflect.KClass

/** De dónde salen los datos de salud. Devuelve totales por día, ambos extremos incluidos. */
interface HealthSource {
    suspend fun read(from: LocalDate, to: LocalDate): List<DayHealth>
}

enum class HealthStatus { READY, PARTIAL, NEEDS_PERMISSION, NEEDS_UPDATE, UNAVAILABLE }

class HealthConnectSource(private val context: Context) : HealthSource {
    private fun client(): HealthConnectClient? =
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context) else null

    suspend fun status(): HealthStatus = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_UNAVAILABLE -> HealthStatus.UNAVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NEEDS_UPDATE
        else -> {
            val granted = granted()
            when {
                granted.containsAll(PERMISSIONS) -> HealthStatus.READY
                granted.isNotEmpty() -> HealthStatus.PARTIAL
                else -> HealthStatus.NEEDS_PERMISSION
            }
        }
    }

    private suspend fun granted(): Set<String> =
        client()?.permissionController?.getGrantedPermissions().orEmpty().intersect(PERMISSIONS)

    /** Cada permiso es independiente: se lee lo que haya concedido y lo demás se queda a cero. */
    override suspend fun read(from: LocalDate, to: LocalDate): List<DayHealth> {
        val client = client() ?: return emptyList()
        val granted = granted()
        val days = mutableMapOf<LocalDate, MutableMap<Metric, Double>>()

        // Los agregados de Health Connect ya evitan contar dos veces los pasos del reloj y del teléfono.
        val metrics = buildSet<AggregateMetric<*>> {
            if (STEPS in granted) add(StepsRecord.COUNT_TOTAL)
            if (FLOORS in granted) add(FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL)
        }
        if (metrics.isNotEmpty()) {
            val range = TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay())
            for (group in client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(metrics, range, Period.ofDays(1)))) {
                val day = days.getOrPut(group.startTime.toLocalDate()) { mutableMapOf() }
                if (STEPS in granted) group.result[StepsRecord.COUNT_TOTAL]?.let { day[Metric.STEPS] = it.toDouble() }
                if (FLOORS in granted) group.result[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL]?.let { day[Metric.FLOORS] = it }
            }
        }

        val sessions = mutableListOf<Session>()
        // El sueño puede empezar el día anterior.
        val range = TimeRangeFilter.between(from.minusDays(1).atStartOfDay(), to.plusDays(1).atStartOfDay())
        if (SLEEP in granted) {
            readAll(client, SleepSessionRecord::class, range).mapTo(sessions) { Session(Metric.SLEEP_MIN, it.startTime, it.endTime) }
        }
        if (EXERCISE in granted) {
            readAll(client, ExerciseSessionRecord::class, range).mapNotNullTo(sessions) { r ->
                exerciseMetric(r.exerciseType)?.let { Session(it, r.startTime, r.endTime) }
            }
        }
        for ((date, minutes) in minutesPerDay(sessions, ZoneId.systemDefault())) {
            if (date in from..to) days.getOrPut(date) { mutableMapOf() }.putAll(minutes)
        }
        return days.map { (date, m) -> DayHealth(date.toString(), m) }.sortedBy { it.date }
    }

    private suspend fun <T : Record> readAll(client: HealthConnectClient, type: KClass<T>, range: TimeRangeFilter): List<T> = buildList {
        var token: String? = null
        do {
            val page = client.readRecords(ReadRecordsRequest(type, range, pageToken = token))
            addAll(page.records)
            token = page.pageToken
        } while (token != null)
    }

    companion object {
        private val STEPS = HealthPermission.getReadPermission(StepsRecord::class)
        private val FLOORS = HealthPermission.getReadPermission(FloorsClimbedRecord::class)
        private val EXERCISE = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        private val SLEEP = HealthPermission.getReadPermission(SleepSessionRecord::class)
        val PERMISSIONS = setOf(STEPS, FLOORS, EXERCISE, SLEEP)

        /** Caminar no cuenta como entrenamiento porque ya cuenta en los pasos. */
        fun exerciseMetric(type: Int): Metric? = when (type) {
            ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> null
            ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING,
            ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS,
            -> Metric.STRENGTH_MIN
            ExerciseSessionRecord.EXERCISE_TYPE_YOGA,
            ExerciseSessionRecord.EXERCISE_TYPE_PILATES,
            ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING,
            ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING,
            -> Metric.CALM_MIN
            else -> Metric.CARDIO_MIN
        }
    }
}

/** Datos inventados, siempre los mismos para cada fecha. Solo se ofrece en las compilaciones de prueba. */
class MadeUpHealthSource : HealthSource {
    override suspend fun read(from: LocalDate, to: LocalDate): List<DayHealth> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { date ->
            val r = Random(date.toEpochDay())
            DayHealth(
                date.toString(),
                buildMap {
                    put(Metric.STEPS, r.nextInt(3000, 13000).toDouble())
                    put(Metric.FLOORS, r.nextInt(0, 16).toDouble())
                    put(Metric.SLEEP_MIN, r.nextInt(330, 500).toDouble())
                    if (r.nextInt(3) == 0) put(Metric.CARDIO_MIN, r.nextInt(20, 60).toDouble())
                    if (r.nextInt(4) == 0) put(Metric.STRENGTH_MIN, r.nextInt(20, 50).toDouble())
                    if (r.nextInt(5) == 0) put(Metric.CALM_MIN, r.nextInt(10, 30).toDouble())
                },
            )
        }.toList()
}
