package io.github.auborddulit.magnumpa

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Assistant
import io.github.auborddulit.magnumpa.ia.FauxClaude
import io.github.auborddulit.magnumpa.ia.Image
import io.github.auborddulit.magnumpa.ia.TextesDeLAssistant
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.nextcloud.ConnexionNavigateur
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Envoyes
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * Le parcours de l'étape 4, geste par geste, face à un faux service Claude, une fausse boîte mail et
 * un faux Nextcloud : déposer un brouillon dans la boîte. Toutes les données sont fictives.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
class ParcoursEtape4Test {
    @get:Rule val regle = createComposeRule()

    private val claude = FauxClaude()
    private val nuage = FauxNextcloud()
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val suivis = Essais.suivis(base, coffre)
    private val nextcloud = Nextcloud(Dav(nuage.client()))
    private val navigateur = ConnexionNavigateur(nuage.client())
    private val preferences = Preferences(Essais.app)

    @After fun arreter() { claude.close(); nuage.close(); boite.close(); base.close() }

    private fun fr(texte: String) = texte.replace("« ", "«\u00A0").replace(" »", "\u00A0»").replace(" ?", "\u00A0?").replace(" :", "\u00A0:")

    /** Un Nextcloud, une boîte et une clé branchés, la tâche du devis reliée à son couvreur, et un brouillon prêt après le premier point. */
    private fun brancher() {
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, nuage.paperasse.versTexte())
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        coffre.ecrire(CoffreFort.CLE_IA, FauxClaude.CLE)
        nuage.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Budget : 9 000 € au plus.")
        val demande = boite.envoye("contact@couverture.example", "Demande de devis toiture", "Bonjour, pouvez-vous chiffrer la toiture ?", jours = 5)
        boite.recu("contact@couverture.example", "Re: Demande de devis toiture", "Voici le devis.", jours = 2, nom = "Martin Couverture", reponseA = demande)
        boite.dossier("Drafts")
        boite.dossier("Notes")
        Tournee(coffre, stock, nextcloud).relire()
        suivis.changer(stock.taches().single().cle) { it.copy(liens = it.liens + Lien.Contact("contact@couverture.example")) }
        preferences.annonceFaite = true
        claude.file += FauxClaude.message(FauxClaude.point(brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture", "Bonjour,\n\nJ'accepte votre devis.\n\nCordialement,"))))
    }

    private fun lancer() {
        val compte = CompteViewModel(
            Essais.app, coffre, { stock }, nextcloud::listes, Dispatchers.Unconfined,
            navigateur::commencer, navigateur::demander, pause = { awaitCancellation() },
        )
        val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { preferences.periode })
        val assistant = Assistant(
            coffre, suivis, preferences, { TextesDeLAssistant("Consignes d'origine.", "À qui dois-je écrire ?", "Relie le contact.") },
            client = claude.claude(), imap = boite.connexion(), fichiers = Fichiers(Dav(nuage.client())), nextcloud = nextcloud,
            pagesDe = { 2 }, alleger = { octets, type -> Image(octets, type) },
        )
        val taches = TachesViewModel(
            Essais.app, { stock }, { Tournee(coffre, stock, nextcloud) }, Dispatchers.Unconfined, { suivis }, { enquete },
            reflexion = {}, assistant = { assistant }, preferences = preferences, patience = {},
        )
        val modeleBoite = BoiteViewModel(Essais.app, coffre, { suivis }, boite.connexion()::tester, Dispatchers.Unconfined)
        val ia = IaViewModel(Essais.app, coffre, claude.claude()::tester, Dispatchers.Unconfined)
        regle.setContent { AppMagnumPA(preferences, compte, taches, ouvrir = { _, _ -> true }, boite = modeleBoite, ia = ia) }
    }

    private fun ecritures() = boite.commandes() intersect setOf("SELECT", "STORE", "UID STORE", "COPY", "UID COPY", "MOVE", "UID MOVE", "EXPUNGE", "UID EXPUNGE", "DELETE", "CREATE", "RENAME")

    @Test
    fun `déposer un brouillon d'un geste depuis l'accueil, en montrant le dossier la première fois`() {
        brancher()
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        // La carte : « Lire » et « Déposer ». Rien n'est encore dans la boîte.
        regle.onNodeWithText("Réponse prête").assertIsDisplayed()
        regle.onNodeWithText("Lire").assertIsDisplayed()
        assertEquals(0, boite.combien("Drafts"))
        assertTrue(preferences.modeTest)

        regle.onNodeWithText("Déposer").performClick()
        // Cette boîte ne dit pas où vont les brouillons : je le demande, une fois, sans deviner d'après le nom.
        regle.onNodeWithText(fr("Où ranger tes brouillons ?")).assertIsDisplayed()
        regle.onNodeWithText("Je ne fais qu'y déposer. Je n'y supprime et n'y remplace rien.").assertExists()
        regle.onNodeWithText("Notes").assertExists()
        regle.onNodeWithText("1 message").assertExists() // le dossier des envoyés
        assertEquals(0, boite.combien("Drafts"))
        regle.onNodeWithText("Drafts").performClick()

        // Un geste : le brouillon est dans la boîte, la carte s'en va, le bandeau dit où. Pas d'« Annuler » : je ne supprime rien.
        regle.onNodeWithText(fr("Déposé dans « Drafts » · ${FauxServeurMail.ADRESSE}")).assertIsDisplayed()
        regle.onNodeWithText("Annuler").assertDoesNotExist()
        regle.onNodeWithText("Réponse prête").assertDoesNotExist()
        val (lettre, marque) = boite.contenu("Drafts").single()
        assertTrue(marque)
        assertEquals("contact@couverture.example", lettre.getHeader("To").single())
        assertEquals("Re: Demande de devis toiture", lettre.subject)
        assertEquals("<essai-2@exemple.fr>", lettre.getHeader("In-Reply-To").single())
        assertEquals(emptySet<String>(), ecritures())
        assertFalse(boite.marques())
        assertEquals(1, boite.combien()); assertEquals(1, boite.combien("Sent")); assertEquals(0, boite.combien("Notes"))
        // Le mode test tient toujours : rien n'a été écrit dans les tâches.
        assertEquals(emptyList<String>(), nuage.fichesEcrites)
        assertEquals("Drafts", Envoyes.depuisTexte(coffre.lire(CoffreFort.BROUILLONS)).choisi)

        // Les réglages montrent le dossier retenu.
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Dossier des brouillons").assertExists()
        regle.onNodeWithText("Drafts").assertExists()
    }

    @Test
    fun `lire un brouillon, le déposer, le retoucher et en déposer un nouveau sans toucher au premier`() {
        brancher()
        coffre.ecrire(CoffreFort.BROUILLONS, Envoyes(choisi = "Drafts").versTexte())
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Lire").performClick()
        regle.onNodeWithText("Je n'envoie rien. Tu le retrouves dans les brouillons de ta boîte : tu relis, et tu envoies toi-même.".let(::fr)).assertExists()
        regle.onNodeWithText("Copier le texte").assertExists()
        regle.onNodeWithText("Déposer dans Brouillons").performScrollTo().performClick()

        regle.onNodeWithText(fr("Déposé dans « Drafts » · ${FauxServeurMail.ADRESSE}")).assertIsDisplayed()
        regle.onNodeWithText("Déposé aujourd'hui à", substring = true).assertExists()
        regle.onNodeWithText("Ouvre ton app de mail pour le relire et l'envoyer.", substring = true).assertExists()
        regle.onNodeWithText("Si tu le retouches, j'en dépose un nouveau. L'ancien reste dans ta boîte : je ne supprime rien.".let(::fr)).assertExists()
        // Déjà déposé : pas de second bouton pour le même texte.
        regle.onNodeWithText("Déposer dans Brouillons").assertDoesNotExist()
        assertEquals(1, boite.combien("Drafts"))

        claude.file += FauxClaude.message("""{"objet":"","texte":"Bonjour,\n\nC'est d'accord.\n\nCordialement,"}""")
        regle.onNodeWithText("Plus court").performScrollTo().performClick()
        regle.onNodeWithText("C'est d'accord.", substring = true).assertExists()
        regle.onNodeWithText("Déposer dans Brouillons").performScrollTo().performClick()
        regle.onNodeWithText(fr("Nouveau brouillon déposé dans « Drafts » · ${FauxServeurMail.ADRESSE}. L'ancien y est toujours.")).assertIsDisplayed()
        val textes = boite.contenu("Drafts").map { (it.first.content as String).replace("\r\n", "\n").trim() }
        assertEquals(listOf("Bonjour,\n\nJ'accepte votre devis.\n\nCordialement,", "Bonjour,\n\nC'est d'accord.\n\nCordialement,"), textes)
        assertEquals(emptySet<String>(), ecritures())
    }

    @Test
    fun `quand la boîte ne répond pas, rien n'est déposé, l'écran le dit et « Réessayer » suffit`() {
        brancher()
        coffre.ecrire(CoffreFort.BROUILLONS, Envoyes(choisi = "Drafts").versTexte())
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Lire").performClick()
        boite.coupure = "APPEND"
        regle.onNodeWithText("Déposer dans Brouillons").performScrollTo().performClick()
        regle.onNodeWithText("Brouillon pas déposé").assertExists()
        regle.onNodeWithText("Rien n'a été écrit.", substring = true).assertExists()
        assertEquals(0, boite.combien("Drafts"))
        // Le brouillon reste prêt.
        regle.onNodeWithText("Déposer dans Brouillons").assertExists()

        boite.coupure = null
        regle.onNodeWithText("Réessayer").performScrollTo().performClick()
        regle.onNodeWithText("Brouillon pas déposé").assertDoesNotExist()
        regle.onNodeWithText("Déposé aujourd'hui à", substring = true).assertExists()
        assertEquals(1, boite.combien("Drafts"))
    }
}
