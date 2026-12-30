package io.github.auborddulit.magnumpa.nextcloud

import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** Le rangement des PDF et des photos dans `Assistant-IA/`, face à un faux Nextcloud. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class FichiersTest {
    private val faux = FauxNextcloud()
    private val fichiers = Fichiers(Dav(faux.client()))
    private val devis = ByteArray(3000) { (it % 251).toByte() }

    @After fun arreter() = faux.close()

    private fun <T> Resultat<T>.valeur(): T = (this as Resultat.Reussi).valeur

    @Test fun `un fichier se range dans le dossier de sa tâche, créé au besoin`() {
        assertEquals("Devis.pdf", fichiers.ranger(faux.compte, "Devis toiture de l'atelier", "Devis.pdf", devis, "application/pdf").valeur())
        assertArrayEquals(devis, faux.fichiers["Assistant-IA/Devis toiture de l'atelier/Devis.pdf"])
        assertEquals(listOf("MKCOL Assistant-IA/", "MKCOL Assistant-IA/Devis toiture de l'atelier/", "PUT Assistant-IA/Devis toiture de l'atelier/Devis.pdf"), faux.ecritures)
    }

    @Test fun `un fichier du même nom n'est jamais remplacé, le nouveau prend un numéro`() {
        faux.deposer("Assistant-IA/Assurance/Courrier.jpg", ByteArray(5) { 1 })
        assertEquals("Courrier 2.jpg", fichiers.ranger(faux.compte, "Assurance", "Courrier.jpg", devis, "image/jpeg").valeur())
        assertEquals("Courrier 3.jpg", fichiers.ranger(faux.compte, "Assurance", "Courrier.jpg", devis, "image/jpeg").valeur())
        assertArrayEquals(ByteArray(5) { 1 }, faux.fichiers["Assistant-IA/Assurance/Courrier.jpg"])
        assertArrayEquals(devis, faux.fichiers["Assistant-IA/Assurance/Courrier 2.jpg"])
    }

    @Test fun `l'app n'écrit que dans Assistant-IA, et ne supprime ni ne déplace rien`() {
        faux.deposer("Documents/Contrat.pdf")
        fichiers.ranger(faux.compte, "../Documents", "../../Contrat.pdf", devis, "application/pdf")
        fichiers.ranger(faux.compte, "Assurance", "Devis.pdf", devis, "application/pdf")
        fichiers.lister(faux.compte, "Assurance")
        fichiers.lire(faux.compte, "Assurance", "Devis.pdf", 10_000)
        assertTrue(faux.ecritures.toString(), faux.ecritures.all { it.substringAfter(' ').startsWith("Assistant-IA/") })
        assertArrayEquals(ByteArray(10), faux.fichiers["Documents/Contrat.pdf"])
        assertEquals(setOf("PROPFIND", "MKCOL", "PUT", "GET"), faux.methodes)
    }

    @Test fun `les noms sont nettoyés pour convenir à tous les ordinateurs`() {
        assertEquals("Devis toiture de l'atelier", Fichiers.nomNet("  Devis : toiture / de l'atelier ?  ", "Tâche"))
        assertEquals("Tâche", Fichiers.nomNet(" ../.. ", "Tâche"))
        assertEquals("Tâche", Fichiers.nomNet("", "Tâche"))
        assertEquals("Courrier assurance.jpg", Fichiers.nomNet("Courrier\tassurance.jpg", "document"))
        assertEquals("document.pdf", Fichiers.nomNet(".pdf", "document"))
        assertEquals("a".repeat(80), Fichiers.nomNet("a".repeat(200), "Tâche"))
        assertEquals("a".repeat(80) + ".pdf", Fichiers.nomNet("a".repeat(200) + ".pdf", "document"))
        assertEquals("Devis 2.pdf", Fichiers.numerote("Devis.pdf", 2))
        assertEquals("Scan 3", Fichiers.numerote("Scan", 3))
    }

    @Test fun `le dossier d'une tâche montre ses PDF et ses photos, même déposés depuis un ordinateur`() {
        faux.deposer("Assistant-IA/Devis toiture/Devis Martin.pdf", ByteArray(4000))
        faux.deposer("Assistant-IA/Devis toiture/Photo du toit.JPG", ByteArray(900))
        faux.deposer("Assistant-IA/Devis toiture/notes.txt")
        faux.deposer("Assistant-IA/Devis toiture/Ancien/vieux.pdf")
        faux.dates["Assistant-IA/Devis toiture/Photo du toit.JPG"] = "Tue, 05 Jan 2027 08:30:00 GMT"
        val lus = fichiers.lister(faux.compte, "Devis toiture").valeur()
        assertEquals(listOf("Photo du toit.JPG", "Devis Martin.pdf"), lus.map { it.nom })
        assertEquals(listOf("image/jpeg", "application/pdf"), lus.map { it.type })
        assertEquals(listOf(900L, 4000L), lus.map { it.taille })
        assertEquals(1799137800000L, lus[0].modifie)
        assertEquals(emptyList<Fichier>(), fichiers.lister(faux.compte, "Tâche sans dossier").valeur())
        assertEquals(setOf("Devis toiture"), fichiers.dossiers(faux.compte).valeur())
        assertTrue(faux.ecritures.isEmpty())
    }

    @Test fun `sans dossier Assistant-IA, il n'y a aucun dossier de tâche, et rien n'est créé`() {
        assertEquals(emptySet<String>(), fichiers.dossiers(faux.compte).valeur())
        assertTrue(faux.fichiers.isEmpty())
    }

    @Test fun `un fichier rangé se relit, sauf s'il est trop gros ou disparu`() {
        faux.deposer("Assistant-IA/Assurance/Devis.pdf", devis)
        assertArrayEquals(devis, fichiers.lire(faux.compte, "Assurance", "Devis.pdf", 10_000).valeur())
        assertNull(fichiers.lire(faux.compte, "Assurance", "Devis.pdf", 100).valeur())
        assertNull(fichiers.lire(faux.compte, "Assurance", "Autre.pdf", 10_000).valeur())
    }

    @Test fun `un Nextcloud plein ou qui refuse le dit, et rien n'est rangé`() {
        faux.plein = true
        assertEquals(Resultat.Rate(Panne.PLUS_DE_PLACE), fichiers.ranger(faux.compte, "Assurance", "Devis.pdf", devis, "application/pdf"))
        assertNull(faux.fichiers["Assistant-IA/Assurance/Devis.pdf"])
        assertEquals(Resultat.Rate(Panne.IDENTIFIANTS_REFUSES), fichiers.lister(faux.compte.copy(motDePasse = "faux"), "Assurance"))
    }

    @Test fun `un renvoi vers un autre serveur arrête tout, sans y envoyer le fichier`() {
        FauxNextcloud().use { autre ->
            faux.autrement["${FauxNextcloud.FICHIERS}/Assistant-IA/"] = MockResponse.Builder().code(307).addHeader("Location", "${autre.adresse}${FauxNextcloud.FICHIERS}/Assistant-IA/").build()
            assertEquals(Resultat.Rate(Panne.RENVOIE_AILLEURS), fichiers.ranger(faux.compte, "Assurance", "Devis.pdf", devis, "application/pdf"))
            assertTrue(autre.recues.isEmpty())
        }
    }
}
