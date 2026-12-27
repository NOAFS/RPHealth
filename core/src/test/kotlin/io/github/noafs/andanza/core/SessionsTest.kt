package io.github.noafs.andanza.core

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
                s(Metric.CARDIO_MIN, "2027-01-01T10:00:00Z", "2027-01-01T11:00:00Z"),
                s(Metric.CARDIO_MIN, "2027-01-01T10:05:00Z", "2027-01-01T10:50:00Z"),
                s(Metric.CARDIO_MIN, "2027-01-01T10:50:00Z", "2027-01-01T11:10:00Z"),
                s(Metric.STRENGTH_MIN, "2027-01-01T18:00:00Z", "2027-01-01T18:30:00Z"),
            ),
            ZoneOffset.UTC,
        )
        assertEquals(mapOf(LocalDate.parse("2027-01-01") to mapOf(Metric.CARDIO_MIN to 70.0, Metric.STRENGTH_MIN to 30.0)), r)
    }

    @Test
    fun `el sueno cuenta para el dia en que te despiertas`() {
        val r = minutesPerDay(listOf(s(Metric.SLEEP_MIN, "2027-01-01T23:00:00Z", "2027-01-02T07:00:00Z")), ZoneOffset.UTC)
        assertEquals(480.0, r.getValue(LocalDate.parse("2027-01-02")).getValue(Metric.SLEEP_MIN), 0.0)
    }
}
