package io.github.noafs.rphealth.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionsTest {
    private fun s(m: Metric, a: String, b: String) = Session(m, Instant.parse(a), Instant.parse(b))

    @Test
    fun `los registros repetidos por dos apps cuentan una vez`() {
        val r = minutesPerDay(
            listOf(
                s(Metric.RUN_MIN, "2027-01-01T10:00:00Z", "2027-01-01T11:00:00Z"),
                s(Metric.RUN_MIN, "2027-01-01T10:05:00Z", "2027-01-01T10:50:00Z"),
                s(Metric.RUN_MIN, "2027-01-01T10:50:00Z", "2027-01-01T11:10:00Z"),
                s(Metric.EXERCISE_MIN, "2027-01-01T18:00:00Z", "2027-01-01T18:30:00Z"),
            ),
            ZoneOffset.UTC,
        )
        assertEquals(mapOf(LocalDate.parse("2027-01-01") to mapOf(Metric.RUN_MIN to 70.0, Metric.EXERCISE_MIN to 30.0)), r)
    }

    @Test
    fun `una meditacion no cuenta dos veces ni a la vez que el ejercicio`() {
        val r = minutesPerDay(
            listOf(
                s(Metric.CALM_MIN, "2027-01-01T08:00:00Z", "2027-01-01T08:20:00Z"),
                s(Metric.CALM_MIN, "2027-01-01T08:01:00Z", "2027-01-01T08:20:00Z"),
                s(Metric.EXERCISE_MIN, "2027-01-01T18:00:00Z", "2027-01-01T18:30:00Z"),
                s(Metric.CALM_MIN, "2027-01-01T18:00:00Z", "2027-01-01T18:35:00Z"),
            ),
            ZoneOffset.UTC,
        )
        assertEquals(mapOf(LocalDate.parse("2027-01-01") to mapOf(Metric.CALM_MIN to 25.0, Metric.EXERCISE_MIN to 30.0)), r)
    }

    @Test
    fun `el sueno cuenta para el dia en que te despiertas`() {
        val r = minutesPerDay(listOf(s(Metric.SLEEP_MIN, "2027-01-01T23:00:00Z", "2027-01-02T07:00:00Z")), ZoneOffset.UTC)
        assertEquals(480.0, r.getValue(LocalDate.parse("2027-01-02")).getValue(Metric.SLEEP_MIN), 0.0)
    }
}
