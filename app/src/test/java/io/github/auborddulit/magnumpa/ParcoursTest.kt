package io.github.auborddulit.magnumpa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.auborddulit.kit.nextcloud.PiloteConnexion
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.mail.ConnexionImap
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.ACCES
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.CONNEXION
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.LISTES
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Tournee
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * Le parcours de l'étape 1, geste par geste, face à un faux Nextcloud : ajouter le compte,
 * choisir la liste, voir les tâches, en ouvrir une. Toutes les données sont fictives.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
class ParcoursTest {
    @get:Rule val regle = createComposeRule()

    private val faux = FauxNextcloud()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val nextcloud = Nextcloud(Dav(faux.client()))
    private val jour = DateTimeFormatter.BASIC_ISO_DATE

    @After fun arreter() { faux.close(); base.close() }

    /** Le temps de l'attente du navigateur : l'essai l'avance lui-même. */
    private val temps = TestCoroutineScheduler()

    /** Les pages que l'app a fait ouvrir dans le navigateur, depuis la dernière fois. */
    private fun ouvertes(): List<String> = generateSequence { shadowOf(Essais.app).nextStartedActivity }.mapNotNull { it.dataString }.toList()

    private fun lancer() {
        val compte = Essais.compte(coffre, stock, faux, temps)
        val suivis = Essais.suivis(base, coffre)
        val enquete = Enquete(coffre, suivis, ConnexionImap(), Fichiers(Dav(faux.client()))) { 90 }
        val taches = TachesViewModel(Essais.app, { stock }, { Tournee(coffre, stock, nextcloud) }, Dispatchers.Unconfined, { suivis }, { enquete }, reflexion = {})
        // Aucune boîte mail dans ce parcours : la connexion ne sert jamais.
        val boite = BoiteViewModel(Essais.app, coffre, { suivis }, ConnexionImap()::tester, Dispatchers.Unconfined)
        regle.setContent { AppMagnumPA(Preferences(Essais.app), compte, taches, boite = boite) }
    }

    private fun ecrireAdresse() = regle.onNodeWithContentDescription("Adresse du serveur").performTextInput("localhost:${faux.serveur.port}")

    /** « camille » se connecte dans son navigateur et touche « Autoriser l'accès » ; l'app le voit à sa demande suivante. */
    private fun accorderDansLeNavigateur() {
        faux.accorde = true
        regle.runOnIdle { temps.advanceTimeBy(PiloteConnexion.PAUSE_SONDAGE + 1) }
    }

    private fun desTaches() {
        faux.fiches["a.ics"] = fiche(
            "UID:a", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Demander trois devis\\, zinc ou bac acier.\\nBudget : 12 000 € au plus.",
            "DUE;VALUE=DATE:${LocalDate.now().plusDays(40).format(jour)}",
        )
        faux.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Relancer le cabinet comptable", "DUE;VALUE=DATE:${LocalDate.now().minusDays(9).format(jour)}")
        faux.fiches["c.ics"] = fiche("UID:c", "SUMMARY:Assurance du local")
        faux.fiches["d.ics"] = fiche("UID:d", "SUMMARY:Déjà faite", "STATUS:COMPLETED", "COMPLETED:20261201T100000Z")
    }

    @Test
    fun `du premier lancement aux taches, puis a une tache`() {
        desTaches()
        lancer()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        // Une adresse, et rien d'autre : ni identifiant, ni mot de passe.
        regle.onNodeWithText("Indique son adresse pour commencer.", substring = true).assertIsDisplayed()
        ecrireAdresse()
        regle.onNodeWithText("Se connecter").performClick()

        // La page de connexion du Nextcloud s'ouvre dans le navigateur, et l'app attend.
        regle.onNodeWithText("Termine la connexion sur la page de ton serveur", substring = true).assertIsDisplayed()
        assertEquals(listOf("${faux.adresse}$CONNEXION/flow/page-inventee"), ouvertes())
        regle.onNodeWithText("Rouvrir la page").performClick()
        regle.waitForIdle()
        assertEquals(1, ouvertes().size)
        assertNull(coffre.empreinte(CoffreFort.COMPTE))
        accorderDansLeNavigateur()

        // Le compte marche : l'app passe au choix de la liste et le dit dans le bandeau.
        regle.onNodeWithText("Connexion réussie · compte enregistré").assertIsDisplayed()
        regle.onNodeWithText("Tes listes").assertIsDisplayed()
        regle.onNodeWithText("Personnel").assertDoesNotExist() // un agenda de rendez-vous
        regle.onNodeWithText("Aucune tâche pour l'instant").assertIsDisplayed() // « Idées », vide, est proposée
        regle.onNodeWithText("3 tâches à faire").assertIsDisplayed()
        regle.onNodeWithText("Paperasse").performClick()

        // Retour à l'accueil, avec les tâches à faire, la plus pressée d'abord.
        regle.onNodeWithText("Je suis maintenant « Paperasse »".replace("« ", "«\u00A0").replace(" »", "\u00A0»")).assertIsDisplayed()
        regle.onNodeWithText("Mode test · rien n'est écrit dans tes tâches").assertIsDisplayed()
        regle.onNodeWithText("Paperasse · 3 tâches · relues", substring = true).assertIsDisplayed()
        regle.onNodeWithText("En retard", substring = true).assertIsDisplayed()
        // Deux tâches sans note : la relance et l'assurance.
        assertEquals(2, regle.onAllNodesWithText("Pas de note").fetchSemanticsNodes().size)
        regle.onNodeWithText("Déjà faite").assertDoesNotExist()
        regle.onNodeWithContentDescription("Faire le point").assertIsDisplayed()

        // Sans boîte mail, l'accueil invite à l'ajouter, et les tâches restent en une seule liste.
        regle.onNodeWithText("Ajoute ta boîte mail").assertIsDisplayed()
        regle.onNodeWithText("À relier", substring = true).assertDoesNotExist()

        // Une tâche : sa note, son échéance, et de quoi la relier.
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        regle.onNodeWithText("Budget : 12 000 € au plus.", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Pour le", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Où dois-je chercher\u00A0?").assertIsDisplayed()
        regle.onNodeWithText("Relie d'abord la tâche.").assertExists()
        regle.onNodeWithContentDescription("Retour").performClick()

        // Le compte est rangé chiffré, avec une adresse en https.
        assertEquals(faux.compte, Compte.depuisTexte(coffre.lire(CoffreFort.COMPTE)!!))
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        // Et du début à la fin, à part la connexion elle-même, l'app n'a fait que lire.
        assertEquals(setOf("POST", "GET", "PROPFIND", "REPORT"), faux.methodes)
        assertTrue(faux.recues.filter { it.startsWith("POST") }.all { it.startsWith("POST $CONNEXION") })
    }

    @Test
    fun `pendant l'attente, Annuler abandonne, et un accord tardif n'enregistre rien`() {
        lancer()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        ecrireAdresse()
        regle.onNodeWithText("Se connecter").performClick()
        regle.onNodeWithText("Annuler").performScrollTo().performClick()
        regle.onNodeWithText("Se connecter").assertIsDisplayed()
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        accorderDansLeNavigateur()
        assertNull(coffre.empreinte(CoffreFort.COMPTE))
        // Un second « Annuler » ramène à l'accueil.
        regle.onNodeWithText("Annuler").performScrollTo().performClick()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `un serveur qui n'est pas un Nextcloud est dit sous le champ, et rien n'est enregistre`() {
        faux.navigateur = false
        lancer()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        ecrireAdresse()
        regle.onNodeWithText("Se connecter").performClick()
        regle.onNodeWithText("Cette adresse ne répond pas comme un serveur Nextcloud", substring = true).assertIsDisplayed()
        assertTrue(ouvertes().isEmpty())
        assertNull(coffre.empreinte(CoffreFort.COMPTE))
    }

    @Test
    fun `une connexion commencee avant la fermeture de l'app reprend a l'ouverture`() {
        // L'app d'avant a demandé une page, puis Android l'a fermée.
        Essais.compte(coffre, stock, faux).pilote.demarrer("localhost:${faux.serveur.port}")
        lancer()
        regle.onNodeWithText("Termine la connexion sur la page de ton serveur", substring = true).assertIsDisplayed()
        // Le navigateur n'est pas rouvert d'office.
        assertTrue(ouvertes().isEmpty())
        accorderDansLeNavigateur()
        regle.onNodeWithText("Tes listes").assertIsDisplayed()
    }

    @Test
    fun `l'acces retire du Nextcloud, l'accueil propose de se reconnecter, sans rien perdre`() {
        desTaches()
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        Tournee(coffre, stock, nextcloud).relire()
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.copy(motDePasse = "retiré").versTexte())
        lancer()
        // Ouvrir l'app ne demande rien au serveur : la panne se voit au premier « Faire le point ».
        regle.onNodeWithText("Ton serveur refuse la connexion").assertDoesNotExist()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Ton serveur refuse la connexion").assertIsDisplayed()
        regle.onNodeWithText("Devis toiture de l'atelier").assertExists()
        regle.onNodeWithText("Se reconnecter").performClick()
        // La connexion commence tout de suite, avec l'adresse du compte.
        regle.onNodeWithText("Termine la connexion sur la page de ton serveur", substring = true).assertIsDisplayed()
        assertEquals(1, ouvertes().size)
        accorderDansLeNavigateur()
        // Retour à l'accueil, avec la même liste.
        regle.onNodeWithText("Ton serveur refuse la connexion").assertDoesNotExist()
        regle.onNodeWithText("Devis toiture de l'atelier").assertExists()
        assertEquals(faux.compte, Compte.depuisTexte(coffre.lire(CoffreFort.COMPTE)!!))
        assertTrue(coffre.empreinte(CoffreFort.LISTE) != null)
    }

    @Test
    fun `se deconnecter depuis les reglages efface le telephone et retire l'acces du Nextcloud`() {
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("localhost:${faux.serveur.port} · connecté en tant que ${FauxNextcloud.IDENTIFIANT}").assertIsDisplayed()
        regle.onNodeWithText("Se déconnecter").performClick()
        regle.onNodeWithText("Se déconnecter\u00A0?").assertIsDisplayed()
        regle.onNodeWithText("Annuler").performClick()
        assertTrue(coffre.empreinte(CoffreFort.COMPTE) != null)

        regle.onNodeWithText("Se déconnecter").performClick()
        regle.onAllNodesWithText("Se déconnecter").onLast().performClick()
        regle.waitForIdle()
        assertNull(coffre.empreinte(CoffreFort.COMPTE))
        assertNull(coffre.empreinte(CoffreFort.LISTE))
        assertTrue(stock.taches().isEmpty())
        regle.onNodeWithText("Se déconnecter").assertDoesNotExist()
        // Seul l'accès de l'app est retiré : ni tâche, ni fichier.
        assertEquals(listOf("DELETE $ACCES"), faux.recues.filter { it.startsWith("DELETE") })
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `Faire le point relit la liste et le dit dans le bandeau`() {
        desTaches()
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        lancer()
        regle.onNodeWithText("Assurance du local").assertExists()
        faux.fiches.remove("c.ics")
        faux.repere = "repere-2"
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("2 tâches relues").assertIsDisplayed()
        regle.onNodeWithText("Assurance du local").assertDoesNotExist()
    }

    @Test
    fun `Nextcloud injoignable, les taches deja lues restent affichees`() {
        desTaches()
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        Tournee(coffre, stock, nextcloud).relire()
        // Le Nextcloud s'éteint avant l'ouverture de l'app.
        faux.close()
        lancer()
        // Ouvrir l'app ne demande rien au serveur : la panne se voit au premier « Faire le point ».
        regle.onNodeWithText("Nextcloud injoignable").assertDoesNotExist()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Nextcloud injoignable").assertIsDisplayed()
        regle.onNodeWithText("Voici les tâches lues", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Réessayer").assertIsDisplayed()
        regle.onNodeWithText("Devis toiture de l'atelier").assertExists()
        regle.onNodeWithText("Mode test", substring = true).assertDoesNotExist()
    }

    @Test
    fun `une liste vide le dit, et explique ou creer une tache`() {
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        lancer()
        regle.onNodeWithText("Aucune tâche dans", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Crée une tâche dans Nextcloud Tâches", substring = true).assertIsDisplayed()
    }

    @Test
    fun `une liste supprimee du Nextcloud propose d'en choisir une autre`() {
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        faux.listeSupprimee = true
        lancer()
        regle.onNodeWithText("Liste introuvable").assertIsDisplayed()
        regle.onNodeWithText("Choisir une liste").performClick()
        regle.onNodeWithText("Tes listes").assertIsDisplayed()
    }

    @Test
    fun `les reglages montrent le compte et la liste, et la liste suivie est cochee`() {
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("localhost:${faux.serveur.port}", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Paperasse").assertIsDisplayed()
        regle.onNodeWithText("Liste de tâches").performClick()
        regle.onNodeWithText("Paperasse").assertIsSelected()
        // Un serveur qui tombe pendant le choix : c'est dit, sans rien changer.
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 503)
        regle.onNodeWithText("Relire les listes").performScrollTo().performClick()
        regle.onNodeWithText("Serveur occupé").assertIsDisplayed()
        assertEquals(faux.paperasse.adresse, coffre.lire(CoffreFort.LISTE)!!.let { io.github.auborddulit.magnumpa.nextcloud.ListeDistante.depuisTexte(it)!!.adresse })
        assertEquals(0, faux.recues("REPORT $LISTES/personnel/"))
    }
}
