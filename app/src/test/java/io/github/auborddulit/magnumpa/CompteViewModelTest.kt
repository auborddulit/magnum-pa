package io.github.auborddulit.magnumpa

import io.github.auborddulit.kit.EtatConnexion
import io.github.auborddulit.kit.nextcloud.Http
import io.github.auborddulit.kit.nextcloud.PiloteConnexion
import io.github.auborddulit.kit.nextcloud.Reponse
import io.github.auborddulit.magnumpa.Essais.tache
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.Connexion
import io.github.auborddulit.magnumpa.nextcloud.ListeDistante
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Le compte, avec la connexion du kit, et le choix de la liste, sans réseau. Toutes les données sont fictives. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CompteViewModelTest {
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val temps = TestCoroutineScheduler()
    private val essayes = mutableListOf<Pair<Compte, Boolean>>()
    private val paperasse = ListeDistante("https://cloud.exemple.fr/remote.php/dav/calendars/camille/paperasse/", "Paperasse", 6)
    private val idees = ListeDistante("https://cloud.exemple.fr/remote.php/dav/calendars/camille/idees/", "Idées", 0)
    private var reponse: Resultat<List<ListeDistante>> = Resultat.Reussi(listOf(idees, paperasse))
    private var changements = 0
    private val demandes = mutableListOf<String>()
    /** Ce que le Nextcloud remet quand l'accord est donné. */
    private var remis = Compte("https://cloud.exemple.fr", "camille", "mot-de-passe-créé-par-nextcloud")

    private val http = Http { r ->
        demandes += "${r.methode} ${r.url}"
        val corps = when {
            r.url.endsWith("/index.php/login/v2") -> """{"poll":{"token":"jeton-inventé","endpoint":"https://cloud.exemple.fr/poll"},"login":"https://cloud.exemple.fr/page"}"""
            r.url.endsWith("/poll") -> """{"server":"${remis.adresse}","loginName":"${remis.identifiant}","appPassword":"${remis.motDePasse}"}"""
            else -> """{"ocs":{"data":{"capabilities":{}}}}"""
        }
        Reponse(200, emptyMap(), corps)
    }

    private fun modele(coffre: CoffreFort = this.coffre): CompteViewModel {
        val fil = UnconfinedTestDispatcher(temps)
        val pilote = Connexion.pilote(coffre, { stock }, http, CoroutineScope(fil), fil)
        return CompteViewModel(Essais.app, coffre, { stock }, { compte, compter -> essayes += compte to compter; reponse }, Dispatchers.Unconfined, pilote)
            .also { it.surChangement = { changements++ } }
    }

    private fun CompteViewModel.connecter() {
        pilote.demarrer("cloud.exemple.fr")
        temps.advanceTimeBy(PiloteConnexion.PAUSE_SONDAGE + 1)
    }

    private fun range() = coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte)

    @After fun fermer() = base.close()

    @Test
    fun `une connexion reussie range le compte au format d'avant, et il revient au prochain lancement`() {
        val m = modele().apply { connecter() }
        assertTrue(m.reussite)
        assertEquals("cloud.exemple.fr", m.serveur)
        assertEquals("camille", m.identifiant)
        assertEquals(remis, range())
        assertEquals(1, changements)
        val relance = modele()
        assertEquals("cloud.exemple.fr", relance.serveur)
        assertFalse(relance.reussite)
    }

    @Test
    fun `le compte d'une version d'avant le kit reste connecte, sans rien demander au serveur`() {
        val ancien = Compte("https://cloud.exemple.fr", "camille", "mot-de-passe-inventé")
        coffre.ecrire(CoffreFort.COMPTE, ancien.versTexte())
        coffre.ecrire(CoffreFort.LISTE, paperasse.versTexte())
        val m = modele()
        assertEquals("cloud.exemple.fr", m.serveur)
        assertEquals("Paperasse", m.liste?.nom)
        assertEquals(ancien, range())
        assertTrue(demandes.isEmpty())
        assertEquals(0, changements)
    }

    @Test
    fun `la demande en cours est gardee chiffree, et reprend si Android ferme l'app`() {
        modele().pilote.demarrer("cloud.exemple.fr")
        assertFalse("jeton" in coffre.empreinte(CoffreFort.CONNEXION)!!)
        assertNull(range())
        val relance = modele()
        assertTrue(relance.seConnecte)
        temps.advanceTimeBy(PiloteConnexion.PAUSE_SONDAGE + 1)
        assertEquals(remis, range())
        assertFalse(relance.seConnecte)
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
    }

    @Test
    fun `une connexion commencee par une version d'avant le kit est simplement oubliee`() {
        coffre.ecrire(CoffreFort.CONNEXION, """{"adresse":"https://cloud.exemple.fr","page":"https://cloud.exemple.fr/p","guichet":"https://cloud.exemple.fr/g","jeton":"x","fin":9999999999999}""")
        assertFalse(modele().seConnecte)
        assertTrue(demandes.isEmpty())
    }

    @Test
    fun `se reconnecter au meme compte garde la liste et ses taches`() {
        val m = modele().apply { connecter(); choisir(paperasse); reussiteDite() }
        stock.remplacer(listOf(tache("aa", "Devis toiture")))
        remis = remis.copy(motDePasse = "nouveau")
        m.reconnecter()
        temps.advanceTimeBy(PiloteConnexion.PAUSE_SONDAGE + 1)
        assertTrue(m.reussite)
        assertEquals("nouveau", range()!!.motDePasse)
        assertEquals("Paperasse", m.liste?.nom)
        assertEquals(1, stock.taches().size)
    }

    @Test
    fun `changer de compte oublie la liste et les taches de l'ancien`() {
        val m = modele().apply { connecter(); choisir(paperasse) }
        stock.remplacer(listOf(tache("aa", "Devis toiture")))
        remis = Compte("https://cloud.exemple.fr", "sacha", "autre")
        m.connecter()
        assertEquals("sacha", m.identifiant)
        assertNull(m.liste)
        assertNull(coffre.lire(CoffreFort.LISTE))
        assertTrue(stock.taches().isEmpty())
    }

    @Test
    fun `se deconnecter efface tout du telephone, puis retire l'acces du Nextcloud`() {
        val m = modele().apply { connecter(); choisir(paperasse) }
        stock.remplacer(listOf(tache("aa", "Devis toiture")))
        coffre.ecrire(CoffreFort.REPERE, "{}")
        m.deconnecter()
        assertNull(m.serveur)
        assertNull(m.liste)
        assertFalse(m.enCours)
        listOf(CoffreFort.COMPTE, CoffreFort.LISTE, CoffreFort.REPERE).forEach { assertNull(coffre.empreinte(it)) }
        assertTrue(stock.taches().isEmpty())
        assertEquals("DELETE https://cloud.exemple.fr/ocs/v2.php/core/apppassword", demandes.last())
        assertNull(modele().serveur)
    }

    @Test
    fun `si le telephone ne peut pas garder le compte, c'est dit et l'acces est retire`() {
        val m = modele(Essais.coffre { throw java.security.KeyStoreException("coffre en panne") }).apply { connecter() }
        assertTrue(m.pasGarde)
        assertFalse(m.reussite)
        assertNull(m.serveur)
        assertEquals(EtatConnexion.Saisie(), m.pilote.etat.value)
        assertTrue(demandes.last().startsWith("DELETE"))
    }

    @Test
    fun `choisir une liste la garde, et elle revient au prochain lancement`() {
        val m = modele().apply { connecter() }
        m.choisir(paperasse)
        assertEquals("Paperasse", m.liste?.nom)
        assertEquals(paperasse, m.choisie)
        assertEquals(2, changements)
        m.choixDit()
        assertNull(m.choisie)
        assertEquals(paperasse.adresse, modele().liste?.adresse)
    }

    @Test
    fun `changer de liste oublie les taches et le repere de l'ancienne`() {
        val m = modele().apply { connecter(); choisir(paperasse) }
        stock.remplacer(listOf(tache("aa", "Devis toiture")))
        coffre.ecrire(CoffreFort.REPERE, "{}")
        m.choisir(paperasse) // la même : rien ne bouge
        assertEquals(1, stock.taches().size)
        m.choisir(idees)
        assertTrue(stock.taches().isEmpty())
        assertNull(coffre.lire(CoffreFort.REPERE))
        assertEquals("Idées", m.liste?.nom)
    }

    @Test
    fun `les listes se cherchent une fois, puis seulement a la demande`() {
        val m = modele().apply { connecter() }
        // Se connecter n'ouvre aucune liste (règle 3).
        assertTrue(essayes.isEmpty())
        m.chercherLesListes()
        m.chercherLesListes()
        assertEquals(listOf(remis to true), essayes)
        reponse = Resultat.Rate(Panne.SANS_RESEAU)
        m.chercherLesListes(encore = true)
        assertEquals(Panne.SANS_RESEAU, m.panneListes)
        assertEquals(listOf(idees, paperasse), m.listes) // les listes déjà trouvées restent
    }
}
