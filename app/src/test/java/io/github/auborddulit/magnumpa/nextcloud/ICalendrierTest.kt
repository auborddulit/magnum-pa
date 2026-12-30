package io.github.auborddulit.magnumpa.nextcloud

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La lecture à la main des fiches de tâches. Toutes les données sont fictives. */
class ICalendrierTest {
    private val paris = ZoneId.of("Europe/Paris")

    private fun fiche(vararg lignes: String) =
        (listOf("BEGIN:VCALENDAR", "VERSION:2.0", "BEGIN:VTODO") + lignes + listOf("END:VTODO", "END:VCALENDAR")).joinToString("\r\n")

    private fun valeur(fichier: String, nom: String) = ICalendrier.taches(fichier).single().first { it.nom == nom }

    @Test
    fun `le titre et la note sont lus, avec leurs retours a la ligne et leurs virgules`() {
        val fichier = fiche("UID:tache-1", "SUMMARY:Devis toiture\\, atelier", "DESCRIPTION:Trois devis.\\nBudget : 12 000 €\\; pas plus.\\\\")
        assertEquals("Devis toiture, atelier", ICalendrier.texte(valeur(fichier, "SUMMARY").valeur))
        assertEquals("Trois devis.\nBudget : 12 000 €; pas plus.\\", ICalendrier.texte(valeur(fichier, "DESCRIPTION").valeur))
    }

    @Test
    fun `une longue ligne coupee par le serveur est recollee`() {
        val fichier = fiche("SUMMARY:Relancer le cabinet comp", " table pour le bilan", "\tde l'année")
        assertEquals("Relancer le cabinet comptable pour le bilande l'année", valeur(fichier, "SUMMARY").valeur)
    }

    @Test
    fun `les lignes d'un rappel ne sont pas prises pour celles de la tache`() {
        val fichier = fiche("SUMMARY:Assurance du local", "BEGIN:VALARM", "DESCRIPTION:Rappel", "TRIGGER:-PT15M", "END:VALARM", "DESCRIPTION:La vraie note")
        val lignes = ICalendrier.taches(fichier).single()
        assertEquals(listOf("SUMMARY", "DESCRIPTION"), lignes.map { it.nom })
        assertEquals("La vraie note", lignes.last().valeur)
    }

    @Test
    fun `un rendez-vous n'est pas une tache, et un fichier vide ne plante pas`() {
        assertTrue(ICalendrier.taches("BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Réunion\nEND:VEVENT\nEND:VCALENDAR").isEmpty())
        assertTrue(ICalendrier.taches("").isEmpty())
        assertTrue(ICalendrier.taches("n'importe quoi\n:::\nEND:VTODO").isEmpty())
    }

    @Test
    fun `les reglages d'une ligne sont lus, meme avec des deux-points entre guillemets`() {
        val p = valeur(fiche("DUE;TZID=\"Europe/Paris\";X-AUTRE=\"a:b;c\":20270115T170000"), "DUE")
        assertEquals("Europe/Paris", p.reglages["TZID"])
        assertEquals("a:b;c", p.reglages["X-AUTRE"])
        assertEquals("20270115T170000", p.valeur)
    }

    @Test
    fun `une echeance au jour pres n'a pas d'heure`() {
        assertEquals(Echeance(LocalDate.of(2027, 1, 15)), ICalendrier.echeance(valeur(fiche("DUE;VALUE=DATE:20270115"), "DUE"), paris))
    }

    @Test
    fun `une echeance en temps universel est ramenee a l'heure du telephone`() {
        // 23 h 30 en temps universel, c'est déjà le lendemain à Paris en hiver.
        val lue = ICalendrier.echeance(valeur(fiche("DUE:20270115T233000Z"), "DUE"), paris)
        assertEquals(Echeance(LocalDate.of(2027, 1, 16), LocalTime.of(0, 30)), lue)
    }

    @Test
    fun `une echeance donnee dans un autre fuseau est ramenee a l'heure du telephone`() {
        val lue = ICalendrier.echeance(valeur(fiche("DUE;TZID=America/Montreal:20270115T120000"), "DUE"), paris)
        assertEquals(Echeance(LocalDate.of(2027, 1, 15), LocalTime.of(18, 0)), lue)
    }

    @Test
    fun `sans fuseau, ou avec un fuseau inconnu, l'heure est gardee telle quelle`() {
        val attendue = Echeance(LocalDate.of(2027, 1, 15), LocalTime.of(17, 0))
        assertEquals(attendue, ICalendrier.echeance(valeur(fiche("DUE:20270115T170000"), "DUE"), paris))
        assertEquals(attendue, ICalendrier.echeance(valeur(fiche("DUE;TZID=Fuseau/Inventé:20270115T170000"), "DUE"), paris))
    }

    @Test
    fun `une echeance illisible est ignoree, sans planter`() {
        assertNull(ICalendrier.echeance(valeur(fiche("DUE:bientôt"), "DUE"), paris))
        assertNull(ICalendrier.echeance(valeur(fiche("DUE:20271345"), "DUE"), paris))
    }
}
