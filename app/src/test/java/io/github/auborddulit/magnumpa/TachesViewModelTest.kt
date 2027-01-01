package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.mail.ConnexionImap
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.LISTES
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.Dispatchers
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Ce que montre l'accueil, face à un faux Nextcloud. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TachesViewModelTest {
    private val faux = FauxNextcloud()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private var heure = 1_000L
    private val tournee = Tournee(coffre, stock, Nextcloud(Dav(faux.client()))) { heure }
    private val suivis = Essais.suivis(base, coffre)
    private val enquete = Enquete(coffre, suivis, ConnexionImap(), Fichiers(Dav(faux.client()))) { 90 }
    private fun modele() = TachesViewModel(Essais.app, { stock }, { tournee }, Dispatchers.Unconfined, { suivis }, { enquete }, reflexion = {})

    @After fun arreter() { faux.close(); base.close() }

    private fun brancher() {
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        faux.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier")
    }

    @Test
    fun `sans compte, l'accueil n'a rien a montrer et ne demande rien`() {
        val m = modele().apply { ouverture() }
        assertNull(m.taches)
        assertNull(m.panne)
        assertFalse(m.enCours)
        assertEquals(0, faux.recues.size)
    }

    @Test
    fun `la liste choisie est lue une premiere fois, sans bandeau`() {
        brancher()
        val m = modele().apply { ouverture() }
        assertEquals(listOf("Devis toiture de l'atelier"), m.taches?.map { it.titre })
        assertEquals(1_000L, m.luLe)
        assertNull(m.annonce)
    }

    @Test
    fun `Faire le point relit et annonce le nombre de taches`() {
        brancher()
        val m = modele().apply { ouverture() }
        faux.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
        faux.repere = "repere-2"
        heure = 2_000L
        m.fairePoint()
        assertEquals(Annonce.Relues(2, null), m.annonce)
        assertEquals(2, m.taches?.size)
        assertEquals(2_000L, m.luLe)
        m.annonceDite()
        assertNull(m.annonce)
    }

    @Test
    fun `sans reseau, les taches gardees restent affichees avec leur date de lecture`() {
        brancher()
        modele().ouverture()
        faux.autrement["$LISTES/paperasse/"] = MockResponse(code = 503)
        heure = 2_000L
        // Un nouveau lancement de l'app, serveur en panne : rien n'est demandé, rien ne rate.
        val demandes = faux.recues.size
        val m = modele().apply { ouverture() }
        assertEquals(demandes, faux.recues.size)
        assertNull(m.panne)
        assertEquals(listOf("Devis toiture de l'atelier"), m.taches?.map { it.titre })
        assertEquals(1_000L, m.luLe)
        m.fairePoint()
        assertEquals(Panne.SERVEUR_OCCUPE, m.panne)
        assertEquals(listOf("Devis toiture de l'atelier"), m.taches?.map { it.titre })
        assertEquals(1_000L, m.luLe)
        assertNull(m.annonce)
        // L'app rouverte ne relit toujours rien, mais dit encore ce qui a raté.
        val apres = faux.recues.size
        assertEquals(Panne.SERVEUR_OCCUPE, modele().apply { ouverture() }.panne)
        assertEquals(apres, faux.recues.size)
        // Le serveur revient : la panne s'efface.
        faux.autrement.clear()
        m.fairePoint()
        assertNull(m.panne)
        assertEquals(2_000L, m.luLe)
    }

    @Test
    fun `une panne au tout premier passage ne montre aucune tache`() {
        brancher()
        faux.autrement["$LISTES/paperasse/"] = MockResponse(code = 401)
        val m = modele().apply { ouverture() }
        assertEquals(Panne.IDENTIFIANTS_REFUSES, m.panne)
        assertNull(m.taches)
    }

    @Test
    fun `quand le compte ou la liste change, les anciennes taches disparaissent tout de suite`() {
        brancher()
        val m = modele().apply { ouverture() }
        coffre.effacer(CoffreFort.LISTE)
        coffre.effacer(CoffreFort.REPERE)
        stock.vider()
        m.changement()
        assertNull(m.taches)
        assertEquals(0L, m.luLe)
        assertNull(m.panne)
    }
}
