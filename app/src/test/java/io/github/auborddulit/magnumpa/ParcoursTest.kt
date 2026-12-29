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
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.LISTES
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Tournee
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import mockwebserver3.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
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

    private fun lancer() {
        val compte = CompteViewModel(Essais.app, coffre, { stock }, nextcloud::listes, Dispatchers.Unconfined)
        val taches = TachesViewModel(Essais.app, { stock }, { Tournee(coffre, stock, nextcloud) }, Dispatchers.Unconfined)
        regle.setContent { AppMagnumPA(Preferences(Essais.app), compte, taches) }
    }

    private fun remplirLeCompte(motDePasse: String = FauxNextcloud.MOT_DE_PASSE) {
        regle.onNodeWithContentDescription("Adresse de ton Nextcloud").performTextInput("localhost:${faux.serveur.port}")
        regle.onNodeWithContentDescription("Identifiant").performTextInput(FauxNextcloud.IDENTIFIANT)
        regle.onNodeWithContentDescription("Mot de passe d'application").performTextInput(motDePasse)
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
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

        // Une tâche, en lecture seule.
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        regle.onNodeWithText("Ta note").assertIsDisplayed()
        regle.onNodeWithText("Budget : 12 000 € au plus.", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Échéance").assertIsDisplayed()
        regle.onNodeWithText("Lecture seule", substring = true).assertExists()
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
