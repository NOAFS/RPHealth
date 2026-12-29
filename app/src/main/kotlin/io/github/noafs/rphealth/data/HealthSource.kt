package io.github.noafs.rphealth.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.feature.ExperimentalMindfulnessSessionApi
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.MindfulnessSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import io.github.noafs.rphealth.core.DayHealth
import io.github.noafs.rphealth.core.Exercise
import io.github.noafs.rphealth.core.Metric
import io.github.noafs.rphealth.core.Session
import io.github.noafs.rphealth.core.minutesPerDay
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.random.Random
import kotlin.reflect.KClass

/** De dónde salen los datos de salud. Devuelve totales por día, ambos extremos incluidos. [exercise] es lo que cuenta como ejercicio. */
interface HealthSource {
    suspend fun read(from: LocalDate, to: LocalDate, exercise: Set<Exercise>): List<DayHealth>
}

enum class HealthStatus { READY, PARTIAL, NEEDS_PERMISSION, NEEDS_UPDATE, UNAVAILABLE }

/** Un permiso aparte, sin el que el juego está completo. */
enum class OptionalAccess { UNAVAILABLE, OFF, ON }

@OptIn(ExperimentalMindfulnessSessionApi::class)
class HealthConnectSource(private val context: Context) : HealthSource {
    private fun client(): HealthConnectClient? =
        if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) HealthConnectClient.getOrCreate(context) else null

    suspend fun status(): HealthStatus = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_UNAVAILABLE -> HealthStatus.UNAVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStatus.NEEDS_UPDATE
        else -> {
            val granted = granted().intersect(PERMISSIONS)
            when {
                granted.containsAll(PERMISSIONS) -> HealthStatus.READY
                granted.isNotEmpty() -> HealthStatus.PARTIAL
                else -> HealthStatus.NEEDS_PERMISSION
            }
        }
    }

    private suspend fun granted(): Set<String> = client()?.permissionController?.getGrantedPermissions().orEmpty()

    /** La meditación que apuntan otras apps. Las versiones antiguas de Health Connect no la guardan: ahí ni se pide ni se lee. */
    suspend fun calm(): OptionalAccess = access(HealthConnectFeatures.FEATURE_MINDFULNESS_SESSION, CALM)

    /** Leer con el juego cerrado, para que los widgets estén al día. */
    suspend fun background(): OptionalAccess = access(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND, BACKGROUND)

    private suspend fun access(feature: Int, permission: String): OptionalAccess = when {
        client()?.features?.getFeatureStatus(feature) != HealthConnectFeatures.FEATURE_STATUS_AVAILABLE -> OptionalAccess.UNAVAILABLE
        permission in granted() -> OptionalAccess.ON
        else -> OptionalAccess.OFF
    }

    /** Cada permiso es independiente: se lee lo que haya concedido y lo demás se queda a cero. */
    override suspend fun read(from: LocalDate, to: LocalDate, exercise: Set<Exercise>): List<DayHealth> {
        val client = client() ?: return emptyList()
        val granted = granted()
        val days = mutableMapOf<LocalDate, MutableMap<Metric, Double>>()

        // El agregado de Health Connect ya evita contar dos veces los pasos del reloj y del teléfono.
        if (STEPS in granted) {
            val range = TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay())
            for (group in client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(StepsRecord.COUNT_TOTAL), range, Period.ofDays(1)))) {
                group.result[StepsRecord.COUNT_TOTAL]?.let { days.getOrPut(group.startTime.toLocalDate()) { mutableMapOf() }[Metric.STEPS] = it.toDouble() }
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
                metricOf(r.exerciseType, exercise)?.let { Session(it, r.startTime, r.endTime) }
            }
        }
        if (calm() == OptionalAccess.ON) {
            readAll(client, MindfulnessSessionRecord::class, range).mapTo(sessions) { Session(Metric.CALM_MIN, it.startTime, it.endTime) }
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
        private val EXERCISE = HealthPermission.getReadPermission(ExerciseSessionRecord::class)
        private val SLEEP = HealthPermission.getReadPermission(SleepSessionRecord::class)
        val PERMISSIONS = setOf(STEPS, EXERCISE, SLEEP)
        val CALM = HealthPermission.getReadPermission(MindfulnessSessionRecord::class)
        const val BACKGROUND = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

        /** Correr y respirar van siempre a lo suyo. Lo demás solo cuenta si la persona lo ha elegido como su ejercicio. */
        fun metricOf(type: Int, exercise: Set<Exercise>): Metric? {
            val kind = when (type) {
                ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> return Metric.RUN_MIN
                ExerciseSessionRecord.EXERCISE_TYPE_GUIDED_BREATHING -> return Metric.CALM_MIN
                ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING, ExerciseSessionRecord.EXERCISE_TYPE_CALISTHENICS -> Exercise.STRENGTH
                ExerciseSessionRecord.EXERCISE_TYPE_YOGA, ExerciseSessionRecord.EXERCISE_TYPE_PILATES, ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> Exercise.YOGA
                ExerciseSessionRecord.EXERCISE_TYPE_WALKING, ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> Exercise.WALKING
                ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> Exercise.CYCLING
                ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> Exercise.SWIMMING
                else -> Exercise.OTHER
            }
            return Metric.EXERCISE_MIN.takeIf { kind in exercise }
        }
    }
}

/** Datos inventados, siempre los mismos para cada fecha. Solo se ofrece en las compilaciones de prueba. */
class MadeUpHealthSource : HealthSource {
    override suspend fun read(from: LocalDate, to: LocalDate, exercise: Set<Exercise>): List<DayHealth> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.map { date ->
            val r = Random(date.toEpochDay())
            DayHealth(
                date.toString(),
                buildMap {
                    put(Metric.STEPS, r.nextInt(3000, 13000).toDouble())
                    put(Metric.SLEEP_MIN, r.nextInt(330, 500).toDouble())
                    if (r.nextInt(3) == 0) put(Metric.RUN_MIN, r.nextInt(20, 60).toDouble())
                    if (r.nextInt(4) == 0) put(Metric.EXERCISE_MIN, r.nextInt(20, 50).toDouble())
                    if (r.nextInt(5) == 0) put(Metric.CALM_MIN, r.nextInt(10, 30).toDouble())
                },
            )
        }.toList()
}
