package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.nextcloud.Echeance
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Les dates telles qu'elles s'écrivent à l'écran. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class DatesTest {
    private val contexte get() = Essais.app
    private val aujourdhui = LocalDate.of(2026, 12, 29)
    private val paris = ZoneId.of("Europe/Paris")
    private fun instant(jour: LocalDate, heure: Int, minute: Int) = LocalDateTime.of(jour, LocalTime.of(heure, minute)).atZone(paris).toInstant().toEpochMilli()
    private fun net(texte: String) = texte.replace('\u00A0', ' ').replace('\u202F', ' ')

    @Test
    fun `l'heure s'ecrit a la francaise`() {
        assertEquals("10 h", net(heureCourte(contexte, LocalTime.of(10, 0))))
        assertEquals("18 h 40", net(heureCourte(contexte, LocalTime.of(18, 40))))
        assertEquals("0 h 05", net(heureCourte(contexte, LocalTime.of(0, 5))))
    }

    @Test
    @Config(qualifiers = "en")
    fun `en anglais, l'heure s'ecrit comme le telephone l'ecrit`() {
        assertEquals("6:40 PM", net(heureCourte(contexte, LocalTime.of(18, 40))))
    }

    @Test
    fun `la pastille dit le retard, aujourd'hui, demain ou le jour`() {
        assertEquals("En retard · 20 déc." to true, echeanceCourte(contexte, Echeance(LocalDate.of(2026, 12, 20)), aujourdhui))
        assertEquals("Pour aujourd'hui" to false, echeanceCourte(contexte, Echeance(aujourdhui, LocalTime.of(8, 0)), aujourdhui))
        assertEquals("Pour demain" to false, echeanceCourte(contexte, Echeance(aujourdhui.plusDays(1)), aujourdhui))
        assertEquals("Pour le 15 janv. 2027" to false, echeanceCourte(contexte, Echeance(LocalDate.of(2027, 1, 15)), aujourdhui))
        assertEquals("Pour le 31 déc." to false, echeanceCourte(contexte, Echeance(LocalDate.of(2026, 12, 31)), aujourdhui))
    }

    @Test
    @Config(qualifiers = "en")
    fun `la pastille en anglais`() {
        assertEquals("Overdue · Dec 20" to true, echeanceCourte(contexte, Echeance(LocalDate.of(2026, 12, 20)), aujourdhui))
        assertEquals("Due Dec 31" to false, echeanceCourte(contexte, Echeance(LocalDate.of(2026, 12, 31)), aujourdhui))
    }

    @Test
    fun `l'echeance d'une tache s'ecrit en toutes lettres`() {
        assertEquals("jeudi 31 décembre", echeanceLongue(contexte, Echeance(LocalDate.of(2026, 12, 31)), aujourdhui))
        assertEquals("vendredi 15 janvier 2027", echeanceLongue(contexte, Echeance(LocalDate.of(2027, 1, 15)), aujourdhui))
        assertEquals("jeudi 31 décembre à 17 h", net(echeanceLongue(contexte, Echeance(LocalDate.of(2026, 12, 31), LocalTime.of(17, 0)), aujourdhui)))
    }

    @Test
    fun `la date de lecture dit a quelle heure, hier ou quel jour`() {
        assertEquals("à 10 h", net(quandLu(contexte, instant(aujourdhui, 10, 0), aujourdhui, paris)))
        assertEquals("hier à 18 h 40", net(quandLu(contexte, instant(aujourdhui.minusDays(1), 18, 40), aujourdhui, paris)))
        assertEquals("le 23 déc. à 9 h", net(quandLu(contexte, instant(LocalDate.of(2026, 12, 23), 9, 0), aujourdhui, paris)))
    }
}
