package io.github.auborddulit.magnumpa.taches

import io.github.auborddulit.magnumpa.Essais
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.LISTES
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.nextcloud.Panne
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Le passage, face à un faux Nextcloud. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TourneeTest {
    private val faux = FauxNextcloud()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Stock(base.taches(), coffre)
    private var heure = 1_000L
    private val tournee = Tournee(coffre, stock, Nextcloud(Dav(faux.client()))) { heure }

    @After fun arreter() { faux.close(); base.close() }

    private fun brancher() {
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        faux.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier")
        faux.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
    }

    private fun titres(bilan: Bilan) = (bilan as Bilan.Lu).taches.map { it.titre }

    @Test
    fun `sans compte ou sans liste, rien n'est demande au serveur`() {
        assertEquals(Bilan.PasPret, tournee.relire())
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        assertEquals(Bilan.PasPret, tournee.relire())
        assertTrue(faux.recues.isEmpty())
    }

    @Test
    fun `le premier passage lit les taches et les garde sur le telephone`() {
        brancher()
        val bilan = tournee.relire()
        assertEquals(listOf("Assurance du local", "Devis toiture de l'atelier"), titres(bilan))
        assertEquals(1_000L, (bilan as Bilan.Lu).quand)
        assertEquals(bilan.taches, stock.taches())
        assertEquals(1_000L, tournee.derniereLecture())
    }

    @Test
    fun `tant que la liste n'a pas change, les taches ne sont pas relues`() {
        brancher()
        tournee.relire()
        heure = 2_000L
        val bilan = tournee.relire()
        assertEquals(1, faux.recues("REPORT"))
        assertEquals(2, faux.recues("PROPFIND"))
        assertEquals(2, titres(bilan).size)
        assertEquals(2_000L, tournee.derniereLecture())
    }

    @Test
    fun `des que la liste change, les taches sont relues`() {
        brancher()
        tournee.relire()
        faux.fiches.remove("a.ics")
        faux.fiches["c.ics"] = fiche("UID:c", "SUMMARY:Révision du bail")
        faux.repere = "repere-2"
        assertEquals(listOf("Assurance du local", "Révision du bail"), titres(tournee.relire()))
        assertEquals(listOf("Assurance du local", "Révision du bail"), stock.taches().map { it.titre })
    }

    @Test
    fun `un passage ne lit que la liste suivie, et n'ecrit rien sur le serveur`() {
        brancher()
        tournee.relire()
        assertEquals(listOf("PROPFIND $LISTES/paperasse/", "REPORT $LISTES/paperasse/"), faux.recues.toList())
    }

    @Test
    fun `en cas de panne, rien n'est ecrit et les taches gardent leur dernier etat connu`() {
        brancher()
        tournee.relire()
        val avant = stock.taches()
        faux.repere = "repere-2"
        faux.fiches.clear()
        faux.autrement["$LISTES/paperasse/"] = MockResponse(code = 503)
        heure = 2_000L
        assertEquals(Bilan.Rate(Panne.SERVEUR_OCCUPE), tournee.relire())
        assertEquals(avant, stock.taches())
        assertEquals(1_000L, tournee.derniereLecture())
    }

    @Test
    fun `une lecture des taches ratee a mi-chemin ne vide pas ce qui etait garde`() {
        brancher()
        tournee.relire()
        faux.repere = "repere-2"
        faux.listeSupprimee = true
        assertEquals(Bilan.Rate(Panne.LISTE_INTROUVABLE), tournee.relire())
        assertEquals(2, stock.taches().size)
    }

    @Test
    fun `si les taches gardees ne s'ouvrent plus, elles sont relues meme sans changement`() {
        brancher()
        tournee.relire()
        base.taches().ecrire(listOf(LigneTache("abimee", "AAAA")))
        assertEquals(2, titres(tournee.relire()).size)
        assertEquals(2, faux.recues("REPORT"))
        assertEquals(2, base.taches().combien())
    }

    @Test
    fun `le repere d'une autre liste ne sert pas a la nouvelle`() {
        brancher()
        tournee.relire()
        // Une autre liste, au même repère : elle doit quand même être lue.
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.copy(adresse = "${faux.adresse}$LISTES/idees/").versTexte())
        assertEquals(0L, tournee.derniereLecture())
        faux.autrement["$LISTES/idees/"] = FauxNextcloud.plusieurs(FauxNextcloud.element("$LISTES/idees/", "<cs:getctag>repere-1</cs:getctag>"))
        tournee.relire()
        assertEquals(2, faux.recues("PROPFIND $LISTES/idees/") + faux.recues("REPORT $LISTES/idees/"))
    }
}
