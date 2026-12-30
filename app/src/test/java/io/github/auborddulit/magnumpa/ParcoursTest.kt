package io.github.auborddulit.magnumpa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.ConnexionNavigateur
import io.github.auborddulit.magnumpa.mail.ConnexionImap
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.CONNEXION
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.LISTES
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Tournee
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * Le parcours de l'étape 1, geste par geste, face à un faux Nextcloud : ajouter le compte,
 * choisir la liste, voir les tâches, en ouvrir une. Toutes les données sont fictives.
 */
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

    private val navigateur = ConnexionNavigateur(faux.client())
    private lateinit var compte: CompteViewModel
    /** Les pages que l'app a fait ouvrir dans le navigateur. */
    private val ouvertes = mutableListOf<String>()
    /** Faux : un téléphone sans navigateur. */
    private var aUnNavigateur = true

    private fun lancer() {
        // Pendant l'attente, l'app ne redemande rien d'elle-même : l'essai dit quand l'utilisateur revient du navigateur.
        compte = CompteViewModel(
            Essais.app, coffre, { stock }, nextcloud::listes, Dispatchers.Unconfined,
            navigateur::commencer, navigateur::demander, pause = { awaitCancellation() },
        )
        val suivis = Essais.suivis(base, coffre)
        val enquete = Enquete(coffre, suivis, ConnexionImap(), Fichiers(Dav(faux.client()))) { 90 }
        val taches = TachesViewModel(Essais.app, { stock }, { Tournee(coffre, stock, nextcloud) }, Dispatchers.Unconfined, { suivis }, { enquete }, reflexion = {})
        // Aucune boîte mail dans ce parcours : la connexion ne sert jamais.
        val boite = BoiteViewModel(Essais.app, coffre, { suivis }, ConnexionImap()::tester, Dispatchers.Unconfined)
        regle.setContent { AppMagnumPA(Preferences(Essais.app), compte, taches, ouvrir = { _, page -> ouvertes += page; aUnNavigateur }, boite = boite) }
    }

    private fun ecrireAdresse() = regle.onNodeWithContentDescription("Adresse de ton Nextcloud").performTextInput("localhost:${faux.serveur.port}")

    /** La connexion manuelle, en secours : l'adresse, puis l'identifiant et un mot de passe d'application. */
    private fun remplirLeCompte(motDePasse: String = FauxNextcloud.MOT_DE_PASSE) {
        ecrireAdresse()
        regle.onNodeWithText("Se connecter avec un mot de passe d'application").performScrollTo().performClick()
        regle.onNodeWithText("Connexion manuelle").assertIsDisplayed()
        regle.onNodeWithText("Pour localhost:${faux.serveur.port}").assertIsDisplayed()
        regle.onNodeWithContentDescription("Identifiant").performTextInput(FauxNextcloud.IDENTIFIANT)
        regle.onNodeWithContentDescription("Mot de passe d'application").performTextInput(motDePasse)
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
    }

    /** « camille » se connecte dans son navigateur, touche « Autoriser l'accès », puis revient dans l'app. */
    private fun accorderDansLeNavigateur() {
        faux.accorde = true
        regle.runOnIdle { compte.regarder() }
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
        remplirLeCompte()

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
        assertEquals(faux.adresse, Compte.depuisTexte(coffre.lire(CoffreFort.COMPTE)!!)!!.adresse)
        // Et du début à la fin, l'app n'a fait que lire.
        assertEquals(setOf("PROPFIND", "REPORT"), faux.methodes)
    }

    @Test
    fun `un mauvais mot de passe est dit sous les champs, et rien n'est enregistre`() {
        lancer()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        remplirLeCompte(motDePasse = "mauvais")
        regle.onNodeWithText("Connexion refusée").assertIsDisplayed()
        regle.onNodeWithText("Rien n'a été enregistré.").assertIsDisplayed()
        assertEquals(null, coffre.empreinte(CoffreFort.COMPTE))
        // La flèche ramène à l'adresse, puis à l'accueil.
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Compte Nextcloud").assertIsDisplayed()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `se connecter par le navigateur, sans ecrire aucun mot de passe dans l'app`() {
        desTaches()
        lancer()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        regle.onNodeWithText("L'adresse que tu tapes pour ouvrir Nextcloud dans le navigateur").assertIsDisplayed()
        // Aucun champ d'identifiant ni de mot de passe sur cet écran.
        regle.onNodeWithContentDescription("Identifiant").assertDoesNotExist()
        regle.onNodeWithContentDescription("Mot de passe d'application").assertDoesNotExist()
        ecrireAdresse()
        regle.onNodeWithText("Se connecter").performClick()

        // La page de connexion du Nextcloud s'ouvre dans le navigateur, et l'app attend.
        regle.onNodeWithText("Termine la connexion dans le navigateur").assertIsDisplayed()
        assertEquals(listOf("${faux.adresse}$CONNEXION/flow/page-inventee"), ouvertes)
        regle.onNodeWithText("Rouvrir le navigateur").performClick()
        regle.waitForIdle()
        assertEquals(2, ouvertes.size)
        assertNull(coffre.empreinte(CoffreFort.COMPTE))

        // L'accord donné, l'app passe toute seule au choix de la liste.
        accorderDansLeNavigateur()
        regle.onNodeWithText("Connexion réussie · compte enregistré").assertIsDisplayed()
        regle.onNodeWithText("Tes listes").assertIsDisplayed()
        regle.onNodeWithText("Paperasse").performClick()
        regle.onNodeWithText("Devis toiture de l'atelier").assertExists()

        // Le compte rangé est celui que Nextcloud a remis, et la demande de connexion n'est plus gardée.
        assertEquals(faux.compte, Compte.depuisTexte(coffre.lire(CoffreFort.COMPTE)!!))
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        // À part la connexion elle-même, l'app n'a fait que lire.
        assertEquals(setOf("POST", "PROPFIND", "REPORT"), faux.methodes)
        assertTrue(faux.recues.filter { it.startsWith("POST") }.all { it.startsWith("POST $CONNEXION") })
        assertEquals(setOf<String?>("Magnum P.A."), faux.noms.toSet())
    }

    @Test
    fun `pendant l'attente, la fleche abandonne et rend l'adresse`() {
        lancer()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        ecrireAdresse()
        regle.onNodeWithText("Se connecter").performClick()
        regle.onNodeWithText("Termine la connexion dans le navigateur").assertIsDisplayed()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Compte Nextcloud").assertIsDisplayed()
        regle.onNodeWithText("localhost:${faux.serveur.port}").assertIsDisplayed()
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
        // Un accord donné après coup n'enregistre rien.
        accorderDansLeNavigateur()
        assertNull(coffre.empreinte(CoffreFort.COMPTE))
        regle.onNodeWithText("Se connecter").assertIsDisplayed()
    }

    @Test
    fun `sans navigateur sur le telephone, l'app le dit et propose la connexion manuelle`() {
        aUnNavigateur = false
        lancer()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        ecrireAdresse()
        regle.onNodeWithText("Se connecter").performClick()
        regle.onNodeWithText("Aucun navigateur trouvé").assertIsDisplayed()
        regle.onNodeWithText("Rien n'a été enregistré.").assertIsDisplayed()
        regle.onNodeWithText("Se connecter avec un mot de passe d'application").assertIsDisplayed()
        assertNull(coffre.empreinte(CoffreFort.CONNEXION))
    }

    @Test
    fun `un Nextcloud sans connexion par le navigateur le dit, et la connexion manuelle marche`() {
        faux.navigateur = false
        lancer()
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        ecrireAdresse()
        regle.onNodeWithText("Se connecter").performClick()
        regle.onNodeWithText("Connexion par le navigateur impossible").assertIsDisplayed()
        assertTrue(ouvertes.isEmpty())
        regle.onNodeWithText("Se connecter avec un mot de passe d'application").performScrollTo().performClick()
        regle.onNodeWithContentDescription("Identifiant").performTextInput(FauxNextcloud.IDENTIFIANT)
        regle.onNodeWithContentDescription("Mot de passe d'application").performTextInput(FauxNextcloud.MOT_DE_PASSE)
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
        regle.onNodeWithText("Tes listes").assertIsDisplayed()
    }

    @Test
    fun `une connexion commencee avant la fermeture de l'app reprend a l'ouverture`() {
        coffre.ecrire(CoffreFort.CONNEXION, navigateur.commencer(faux.adresse).let { (it as io.github.auborddulit.magnumpa.nextcloud.Resultat.Reussi).valeur.versTexte() })
        lancer()
        regle.onNodeWithText("Termine la connexion dans le navigateur").assertIsDisplayed()
        // Le navigateur n'est pas rouvert d'office.
        assertTrue(ouvertes.isEmpty())
        accorderDansLeNavigateur()
        regle.onNodeWithText("Tes listes").assertIsDisplayed()
    }

    @Test
    fun `le compte connecte se teste et s'oublie depuis les reglages`() {
        coffre.ecrire(CoffreFort.COMPTE, faux.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, faux.paperasse.versTexte())
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        // Deux lignes « Compte » dans les réglages : celle du Nextcloud vient en premier.
        regle.onAllNodesWithText("Compte")[0].performClick()
        regle.onNodeWithText("Connecté").assertIsDisplayed()
        regle.onNodeWithText("localhost:${faux.serveur.port}").assertIsDisplayed()
        regle.onNodeWithText(FauxNextcloud.IDENTIFIANT).assertIsDisplayed()
        // Plus aucun champ ici : le mot de passe d'application ne se retape pas.
        regle.onNodeWithContentDescription("Mot de passe d'application").assertDoesNotExist()
        regle.onNodeWithText("Tester la connexion").performClick()
        regle.onNodeWithText("Connexion réussie").assertIsDisplayed()
        // Tester n'ouvre aucune autre liste que celle qui est suivie (règle 3).
        assertEquals(0, faux.recues("REPORT $LISTES/idees/"))

        // L'accès retiré côté Nextcloud : l'app le dit, et garde le compte tant que l'utilisateur ne l'oublie pas.
        faux.autrement["/remote.php/dav/"] = MockResponse(code = 401)
        regle.onNodeWithText("Tester la connexion").performClick()
        regle.onNodeWithText("Connexion refusée").assertIsDisplayed()
        regle.onNodeWithText("Nextcloud refuse l'accès enregistré", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Ton compte reste enregistré sur ton téléphone.").assertIsDisplayed()
        // Le bandeau « Connexion réussie » du premier essai ne reste pas à contredire l'encadré.
        regle.onNodeWithText("Connexion réussie").assertDoesNotExist()

        regle.onNodeWithText("Oublier ce compte").performScrollTo().performClick()
        regle.onNodeWithText("Oublier").performClick()
        regle.onNodeWithText("Se connecter").assertIsDisplayed()
        assertNull(coffre.empreinte(CoffreFort.COMPTE))
        assertNull(coffre.empreinte(CoffreFort.LISTE))
        // Oublier n'a rien demandé au Nextcloud : l'app n'y supprime rien.
        assertEquals(setOf("PROPFIND", "REPORT"), faux.methodes)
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
        regle.onNodeWithText("localhost:${faux.serveur.port}").assertIsDisplayed()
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
