package io.github.auborddulit.magnumpa.nextcloud

import io.github.auborddulit.magnumpa.taches.Tache
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** L'écriture de la note d'une tâche (règles 3 et 4), face à un faux Nextcloud. Données fictives. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class NoteTest {
    private val faux = FauxNextcloud()
    private val maintenant = Instant.parse("2027-01-12T11:00:00Z")
    private val nextcloud = Nextcloud(Dav(faux.client()), { maintenant })
    private val liste = ListeDistante(faux.adresse + FauxNextcloud.LISTES + "/paperasse/", "Paperasse")

    @After fun arreter() = faux.close()

    private fun <T> Resultat<T>.valeur(): T = (this as? Resultat.Reussi)?.valeur ?: error("raté : $this")
    private fun Resultat<*>.panne(): Panne = (this as? Resultat.Rate)?.panne ?: error("réussi alors qu'un échec était attendu")
    private fun tache(nom: String) = Tache(nom, "${liste.adresse}$nom", "\"e\"", "uid", "Titre", "", null)
    private fun ecrire(nom: String, changer: (String) -> String?) = nextcloud.ecrireNote(faux.compte, liste, tache(nom), changer)
    private fun ecritures() = faux.recues.filter { it.startsWith("PUT ") }

    private val fiche = listOf(
        "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Appli inventée//FR", "BEGIN:VTODO", "UID:uid-toiture", "DTSTAMP:20270104T090000Z",
        "LAST-MODIFIED:20270104T090000Z", "SUMMARY:Devis toiture\\, atelier", "DESCRIPTION:Dossier n° 14.\\nRappeler M. Martin\\; avant",
        "  vendredi.", "X-CHAMP-INCONNU;PARAM=1:à garder tel quel", "PRIORITY:5", "BEGIN:VALARM", "ACTION:DISPLAY", "DESCRIPTION:Rappel",
        "TRIGGER:-PT1H", "END:VALARM", "END:VTODO", "END:VCALENDAR", "",
    ).joinToString("\r\n")

    @Test fun `seule la ligne de la note change, tout le reste est rendu tel quel`() {
        val nouvelle = ICalendrier.avecNote(fiche, "Dossier n° 14.\n\n--- Magnum P.A. ---\nLiens : a.example ; devis, toiture\n--- fin Magnum P.A. ---", maintenant)!!
        val avant = fiche.split("\r\n")
        val apres = nouvelle.split("\r\n")
        // Tout ce qui n'est ni la note ni la date de modification est identique, dans le même ordre.
        fun reste(lignes: List<String>) = lignes.filterNot { it.startsWith("DESCRIPTION:Dossier") || it.startsWith(" ") || it.startsWith("LAST-MODIFIED") }
        assertEquals(reste(avant), reste(apres))
        assertTrue("LAST-MODIFIED:20270112T110000Z" in apres)
        assertTrue("X-CHAMP-INCONNU;PARAM=1:à garder tel quel" in apres)
        // La note de l'alarme, plus bas, n'est pas celle de la tâche : elle ne bouge pas.
        assertTrue("DESCRIPTION:Rappel" in apres)
        assertEquals("Dossier n° 14.\n\n--- Magnum P.A. ---\nLiens : a.example ; devis, toiture\n--- fin Magnum P.A. ---", ICalendrier.note(nouvelle))
        assertEquals("Devis toiture, atelier", ICalendrier.taches(nouvelle).single().first { it.nom == "SUMMARY" }.let { ICalendrier.texte(it.valeur) })
        // Aucune ligne ne dépasse ce que le format permet.
        assertTrue(apres.all { it.toByteArray().size <= 75 })
    }

    @Test fun `une note s'ajoute à une tâche qui n'en avait pas, et les réglages de la ligne sont gardés`() {
        val sans = FauxNextcloud.fiche("UID:u", "SUMMARY:Sans note")
        val avec = ICalendrier.avecNote(sans, "Première note", maintenant)!!
        assertEquals(sans.replace("END:VTODO", "DESCRIPTION:Première note\r\nEND:VTODO"), avec)
        val reglee = FauxNextcloud.fiche("UID:u", "DESCRIPTION;ALTREP=\"cid:a:b\";LANGUAGE=fr:Ancienne", "SUMMARY:Titre")
        assertTrue("DESCRIPTION;ALTREP=\"cid:a:b\";LANGUAGE=fr:Nouvelle" in ICalendrier.avecNote(reglee, "Nouvelle", maintenant)!!.split("\r\n"))
        assertNull(ICalendrier.avecNote("BEGIN:VCALENDAR\r\nEND:VCALENDAR", "x", maintenant))
    }

    @Test fun `la note d'une tâche qui se répète est celle de sa fiche principale`() {
        val fiche = listOf(
            "BEGIN:VCALENDAR", "BEGIN:VTODO", "UID:u", "RECURRENCE-ID:20270105T090000Z", "DESCRIPTION:Une fois", "END:VTODO",
            "BEGIN:VTODO", "UID:u", "RRULE:FREQ=WEEKLY", "DESCRIPTION:Chaque semaine", "END:VTODO", "END:VCALENDAR",
        ).joinToString("\n")
        assertEquals("Chaque semaine", ICalendrier.note(fiche))
        val ecrite = ICalendrier.avecNote(fiche, "Nouvelle", maintenant)!!
        assertEquals(fiche.replace("DESCRIPTION:Chaque semaine", "DESCRIPTION:Nouvelle"), ecrite)
    }

    @Test fun `un texte libre fait l'aller et retour, accents, virgules et longues lignes compris`() {
        val textes = listOf("", "Simple", "Virgule, point-virgule ; barre \\ et \\n écrit", "Ligne 1\nLigne 2\n\nLigne 4", "é".repeat(200), "🙂".repeat(60), "a".repeat(74) + "é" + "b".repeat(80))
        textes.forEach { texte ->
            val fiche = ICalendrier.avecNote(FauxNextcloud.fiche("UID:u", "SUMMARY:T"), texte, maintenant)!!
            assertEquals(texte, ICalendrier.note(fiche))
            assertTrue(fiche.split("\r\n").all { it.toByteArray().size <= 75 })
        }
    }

    @Test fun `la note est écrite seulement si la tâche n'a pas changé depuis sa lecture`() {
        faux.fiches["toiture.ics"] = fiche
        assertEquals(true, ecrire("toiture.ics") { it + "\nAjout." }.valeur())
        assertEquals("Dossier n° 14.\nRappeler M. Martin; avant vendredi.\nAjout.", ICalendrier.note(faux.fiches["toiture.ics"]!!))
        assertEquals(listOf("toiture.ics"), faux.fichesEcrites)
        // Rien à changer : rien n'est écrit.
        assertEquals(false, ecrire("toiture.ics") { null }.valeur())
        assertEquals(false, ecrire("toiture.ics") { it }.valeur())
        assertEquals(1, ecritures().size)
    }

    @Test fun `si la tâche change entre la lecture et l'écriture, l'app relit puis réessaie, sans écraser`() {
        faux.fiches["toiture.ics"] = fiche
        faux.entreDeux = { nom ->
            // Pendant que l'app préparait sa note, l'utilisateur a complété la sienne depuis son ordinateur.
            faux.fiches[nom] = fiche.replace("DESCRIPTION:Dossier n° 14.", "DESCRIPTION:Dossier n° 15.")
            faux.versions[nom] = 7
        }
        val vues = mutableListOf<String>()
        assertEquals(true, ecrire("toiture.ics") { vues += it; "$it\nAjout." }.valeur())
        assertEquals(2, vues.size)
        assertTrue(vues[0].startsWith("Dossier n° 14.") && vues[1].startsWith("Dossier n° 15."))
        assertEquals("Dossier n° 15.\nRappeler M. Martin; avant vendredi.\nAjout.", ICalendrier.note(faux.fiches["toiture.ics"]!!))
        assertEquals(2, ecritures().size)
    }

    @Test fun `l'app n'écrit jamais ailleurs que dans la liste suivie`() {
        faux.fiches["toiture.ics"] = fiche
        val ailleurs = listOf(
            faux.adresse + FauxNextcloud.LISTES + "/idees/toiture.ics",
            faux.adresse + FauxNextcloud.LISTES + "/paperasse/../idees/toiture.ics",
            faux.adresse + FauxNextcloud.LISTES + "/paperasse/sous/toiture.ics",
            faux.adresse + FauxNextcloud.FICHIERS + "/Assistant-IA/toiture.ics",
            "https://ailleurs.example/remote.php/dav/calendars/camille/paperasse/toiture.ics",
            liste.adresse, "pas une adresse",
        )
        ailleurs.forEach { adresse ->
            val tache = Tache("x", adresse, "\"e\"", "uid", "Titre", "", null)
            assertEquals(Panne.AUTRE, nextcloud.ecrireNote(faux.compte, liste, tache) { "$it\nAjout." }.panne())
        }
        assertEquals(emptyList<String>(), faux.recues)
    }

    @Test fun `une tâche terminée, disparue ou sans repère de version n'est pas réécrite`() {
        faux.fiches["faite.ics"] = FauxNextcloud.fiche("UID:u", "SUMMARY:Faite", "STATUS:COMPLETED", "DESCRIPTION:Note")
        assertEquals(false, ecrire("faite.ics") { "$it\nAjout." }.valeur())
        assertEquals(false, ecrire("disparue.ics") { "$it\nAjout." }.valeur())
        faux.fiches["toiture.ics"] = fiche
        faux.sansEtiquette = true
        assertEquals(Panne.REPONSE_ILLISIBLE, ecrire("toiture.ics") { "$it\nAjout." }.panne())
        assertEquals(0, ecritures().size)
        assertFalse(faux.recues.any { it.startsWith("DELETE") || it.startsWith("MOVE") || it.startsWith("PROPPATCH") })
    }
}
