package io.github.auborddulit.magnumpa

import android.content.ClipboardManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Assistant
import io.github.auborddulit.magnumpa.ia.FauxClaude
import io.github.auborddulit.magnumpa.ia.Image
import io.github.auborddulit.magnumpa.ia.TextesDeLAssistant
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * Le parcours de l'étape 3, geste par geste, face à un faux service Claude, une fausse boîte mail et
 * un faux Nextcloud : ajouter la clé, faire le point, répondre, lire et copier un brouillon, quitter
 * le mode test. Toutes les données sont fictives.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
class ParcoursEtape3Test {
    @get:Rule val regle = createComposeRule()

    private val claude = FauxClaude()
    private val nuage = FauxNextcloud()
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val suivis = Essais.suivis(base, coffre)
    private val nextcloud = Nextcloud(Dav(nuage.client()))
    private val preferences = Preferences(Essais.app)

    @After fun arreter() { claude.close(); nuage.close(); boite.close(); base.close() }

    private fun fr(texte: String) = texte.replace("« ", "«\u00A0").replace(" »", "\u00A0»").replace(" ?", "\u00A0?").replace(" :", "\u00A0:")

    /** Un Nextcloud et une boîte branchés, la tâche du devis déjà reliée à son couvreur. */
    private fun brancher(cle: Boolean = true) {
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, nuage.paperasse.versTexte())
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        if (cle) coffre.ecrire(CoffreFort.CLE_IA, FauxClaude.CLE)
        nuage.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Budget : 9 000 € au plus.")
        nuage.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
        val demande = boite.envoye("contact@couverture.example", "Demande de devis toiture", "Bonjour, pouvez-vous chiffrer la toiture ?", jours = 5)
        boite.recu("contact@couverture.example", "Re: Demande de devis toiture", "Voici le devis.", jours = 2, nom = "Martin Couverture", reponseA = demande)
        Tournee(coffre, stock, nextcloud).relire()
        val devis = stock.taches().first { it.titre.startsWith("Devis") }.cle
        suivis.changer(devis) { it.copy(liens = it.liens + Lien.Contact("contact@couverture.example")) }
    }

    private fun lancer() {
        val compte = Essais.compte(coffre, stock, nuage)
        val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { preferences.periode })
        val assistant = Assistant(
            coffre, suivis, preferences, { TextesDeLAssistant("Consignes d'origine.", "À qui dois-je écrire ?", "Relie le contact.") },
            client = claude.claude(), imap = boite.connexion(), fichiers = Fichiers(Dav(nuage.client())), nextcloud = nextcloud,
            pagesDe = { 2 }, alleger = { octets, type -> Image(octets, type) },
        )
        // Dans ces parcours, personne n'annule : le point se refait sans attendre.
        val taches = TachesViewModel(
            Essais.app, { stock }, { Tournee(coffre, stock, nextcloud) }, Dispatchers.Unconfined, { suivis }, { enquete },
            reflexion = {}, assistant = { assistant }, preferences = preferences, patience = {},
        )
        val modeleBoite = BoiteViewModel(Essais.app, coffre, { suivis }, boite.connexion()::tester, Dispatchers.Unconfined)
        val ia = IaViewModel(Essais.app, coffre, claude.claude()::tester, Dispatchers.Unconfined)
        regle.setContent { AppMagnumPA(preferences, compte, taches, ouvrir = { _, _ -> true }, boite = modeleBoite, ia = ia) }
    }

    @Test
    fun `ajouter sa clé, de l'accueil jusqu'au premier point`() {
        brancher(cle = false)
        lancer()
        // Sans clé, l'accueil reste celui de l'étape 2, avec une invitation.
        regle.onNodeWithText("Demande-moi mon avis").assertIsDisplayed()
        regle.onNodeWithText("Ajouter ma clé").performClick()

        // D'abord ce qui sortira du téléphone : rien n'est enregistré sans « J'ai compris ».
        regle.onNodeWithText("Avant d'ajouter ta clé").assertIsDisplayed()
        regle.onNodeWithText("Ce qui sortira du téléphone").assertExists()
        regle.onNodeWithText(fr("Une partie vient d'autres personnes : tes correspondants, tes fournisseurs.")).assertExists()
        regle.onNodeWithText("Jamais plus de 30 appels par jour.").assertExists()
        assertEquals(0, claude.chemins.size)
        regle.onNodeWithText("J'ai compris, continuer").performScrollTo().performClick()

        regle.onNodeWithText("Clé Claude").assertIsDisplayed()
        regle.onNodeWithText("Le test ne coûte rien et n'envoie aucune de tes données.").assertExists()
        // Une mauvaise clé : l'écran le dit, et rien n'est gardé.
        regle.onNodeWithContentDescription("Clé API").performTextInput("sk-ant-une-mauvaise-cle-inventee")
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
        regle.onNodeWithText("Claude refuse ta clé").assertExists()
        regle.onNodeWithText("Rien n'a été enregistré.", substring = true).assertExists()
        assertNull(coffre.lire(CoffreFort.CLE_IA))
        // La clé ne s'affiche jamais en clair : le champ ne montre que des points.
        regle.onNodeWithContentDescription("Clé API").assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("•".repeat(32))))
        regle.onNodeWithContentDescription("Clé API").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))

        // La bonne clé : testée, enregistrée, et retour à l'accueil, qui dit où on en est et range les tâches par état.
        regle.onNodeWithContentDescription("Clé API").performTextReplacement(FauxClaude.CLE)
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
        regle.onNodeWithText("Clé enregistrée · elle marche").assertIsDisplayed()
        assertEquals(FauxClaude.CLE, coffre.lire(CoffreFort.CLE_IA))
        regle.onNodeWithText("À toi · 1").assertIsDisplayed()
        regle.onNodeWithText("1 chose à faire").assertIsDisplayed()
        regle.onNodeWithText("Pas à jour · 1").assertExists()
        regle.onNodeWithText("Demande-moi mon avis").assertDoesNotExist()
        // Seul le test de la clé est parti : aucune tâche, aucun mail.
        assertEquals(listOf("GET /v1/models", "GET /v1/models"), claude.chemins)

        // Le premier « Faire le point » dit ce qui va partir, et attend.
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("1 tâche va partir vers Claude").assertIsDisplayed()
        regle.onNodeWithText(fr("« Assurance du local » n'a pas de lien : elle ne part pas.")).assertExists()
        assertEquals(0, claude.demandes.size)
        claude.file += FauxClaude.message(FauxClaude.point(questions = listOf(FauxClaude.question("Tu acceptes le devis ?", "8 420 € TTC, valable un mois.", "Oui", "Non"))))
        regle.onNodeWithText("Continuer").performClick()
        regle.onNodeWithText("1 point fait").assertIsDisplayed()
        assertEquals(1, claude.demandes.size)
        // La tâche sans lien n'est pas partie.
        assertFalse("Assurance du local" in claude.donnees())
    }

    @Test
    fun `répondre à une question d'un geste, depuis l'accueil`() {
        brancher()
        preferences.annonceFaite = true
        claude.file += FauxClaude.message(FauxClaude.point(questions = listOf(FauxClaude.question("Tu acceptes le devis ?", "8 420 € TTC, valable un mois.", "Oui", "Non"))))
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()

        // La carte : le nom de la tâche en petit, la question, son contexte, les réponses et « Autre… ».
        regle.onNodeWithText("Tu acceptes le devis ?").assertIsDisplayed()
        regle.onNodeWithText("8 420 € TTC, valable un mois.").assertIsDisplayed()
        regle.onNodeWithText("Non").assertIsDisplayed()
        regle.onNodeWithText("Autre…").assertIsDisplayed()
        regle.onNodeWithText("À toi · 2").assertIsDisplayed()

        claude.file += FauxClaude.message(FauxClaude.point("Devis accepté. Je t'ai préparé la réponse.", brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture", "Bonjour,\n\nJ'accepte votre devis.\n\nCordialement,\n[À COMPLÉTER]"))))
        regle.onNodeWithText("Oui").performClick()
        // Un geste : la réponse est notée, la question s'en va, et le point se refait avec elle.
        regle.onNodeWithText("Réponse notée · Oui").assertIsDisplayed()
        regle.onNodeWithText("Tu acceptes le devis ?").assertDoesNotExist()
        assertEquals(2, claude.demandes.size)
        assertTrue("réponse de l'utilisateur : Oui" in claude.donnees())

        // Le brouillon arrive à son tour : « Lire » l'ouvre, et son texte se copie.
        regle.onNodeWithText("Réponse prête").assertIsDisplayed()
        regle.onNodeWithText("Lire").performClick()
        regle.onNodeWithText(fr("À : contact@couverture.example")).assertIsDisplayed()
        regle.onNodeWithText(fr("Objet : Re: Demande de devis toiture")).assertIsDisplayed()
        regle.onNodeWithText("J'accepte votre devis.", substring = true).assertExists()
        regle.onNodeWithText("Il reste 1 repère [À COMPLÉTER] à remplir avant d'envoyer.").assertExists()
        regle.onNodeWithText("Rien n'est envoyé. Tu l'envoies depuis ton app de mail.").assertExists()
        regle.onNodeWithText("Copier le texte").performScrollTo().performClick()
        regle.onNodeWithText("Texte copié · colle-le dans ton app de mail").assertIsDisplayed()
        val presse = Essais.app.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals("Bonjour,\n\nJ'accepte votre devis.\n\nCordialement,\n[À COMPLÉTER]", presse)

        // Rien n'a été écrit dans la boîte ni dans les tâches : aucun brouillon déposé, aucune note changée.
        assertFalse(boite.marques())
        assertFalse(boite.commandes().any { it in setOf("APPEND", "UID STORE", "STORE", "UID COPY", "UID MOVE", "EXPUNGE") })
        assertEquals(1, boite.combien())
        assertEquals(emptyList<String>(), nuage.fichesEcrites)
    }

    @Test
    fun `retoucher un brouillon d'un geste, puis annuler`() {
        brancher()
        preferences.annonceFaite = true
        claude.file += FauxClaude.message(FauxClaude.point(brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture", "Bonjour,\n\nPourriez-vous revoir votre prix ?\n\nCordialement,"))))
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Lire").performClick()
        regle.onNodeWithContentDescription("Dis-moi quoi changer…").performClick()
        regle.onNodeWithText("Une retouche compte comme un appel à Claude.").assertExists()

        claude.file += FauxClaude.message("""{"objet":"Re: Demande de devis toiture","texte":"Bonjour,\n\nJe vous demande de revoir votre prix.\n\nCordialement,"}""")
        regle.onNodeWithText("Plus ferme").performScrollTo().performClick()
        regle.onNodeWithText("Brouillon réécrit · plus ferme").assertIsDisplayed()
        regle.onNodeWithText("Je vous demande de revoir votre prix.", substring = true).assertExists()
        // La retouche ne reçoit que le brouillon et la demande : ni mail, ni note, ni fichier.
        assertFalse("Voici le devis." in claude.donnees())
        assertFalse("Budget" in claude.donnees())
        // Le destinataire ne change pas : il a déjà été revérifié.
        regle.onNodeWithText(fr("À : contact@couverture.example")).assertExists()

        regle.onNodeWithText("Annuler").performClick()
        regle.onNodeWithText("Pourriez-vous revoir votre prix ?", substring = true).assertExists()
    }

    @Test
    fun `écrire sa propre réponse avec « Autre… »`() {
        brancher()
        preferences.annonceFaite = true
        claude.file += FauxClaude.message(FauxClaude.point(questions = listOf(FauxClaude.question("Pour quand veux-tu les travaux ?"))))
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        // Sans réponse évidente, la carte propose seulement d'écrire.
        regle.onNodeWithText("Répondre…").performClick()
        regle.onNodeWithContentDescription("Ta réponse").performTextInput("Avant la fin mars")
        regle.onNodeWithText("Répondre").performClick()
        regle.onNodeWithText("Réponse notée · Avant la fin mars").assertIsDisplayed()
        assertTrue("réponse de l'utilisateur : Avant la fin mars" in claude.donnees())
    }

    @Test
    fun `la tâche montre le point, les devis, les brouillons et ce que j'écrirais dans sa note`() {
        brancher()
        preferences.annonceFaite = true
        claude.file += FauxClaude.message(
            FauxClaude.point(
                questions = listOf(FauxClaude.question("Tu retiens quelle offre ?", "", "Martin", "Durand")),
                devis = listOf(FauxClaude.devis("Devis Martin.pdf", "Martin Couverture", "8 420 € TTC"), FauxClaude.devis("Devis Durand.pdf", "Durand Toitures", "9 150 € TTC")),
                comparaison = "Durand est 730 € plus cher, avec la dépose comprise.",
            ),
        )
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("2 choses à faire").assertIsDisplayed()
        regle.onNodeWithText("J'ai fini", substring = true).assertExists()
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()

        // Tout en haut : c'est à moi de jouer, et la question est là.
        regle.onNodeWithText("C'est à toi").assertIsDisplayed()
        regle.onNodeWithText("Il manque ton choix pour continuer.").assertIsDisplayed()
        regle.onNodeWithText("Tu retiens quelle offre ?").assertExists()

        // « Point du … » est le titre de la section, et aussi une ligne de mon bloc, plus bas.
        regle.onNode(hasText("Point du", substring = true) and isHeading()).assertExists()
        regle.onNodeWithText("Deux devis reçus. Il te reste à choisir.").assertExists()
        regle.onNodeWithText(fr("Ensuite : Choisir une offre.")).assertExists()
        regle.onNodeWithText("Martin Couverture").assertExists()
        regle.onNodeWithText("9 150 € TTC · valable jusqu'au 31 janvier 2027").assertExists()
        regle.onNodeWithText("Durand est 730 € plus cher, avec la dépose comprise.").assertExists()
        regle.onNodeWithText("Montants relevés par l'IA, à vérifier sur le PDF.").assertExists()
        // Mode test : le bloc de la note est montré, pas écrit.
        // Le bandeau du point recouvre encore le bas de l'écran : le geste est fait sur la ligne elle-même.
        regle.onNodeWithText("Ta note et la mienne").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        regle.onNodeWithText("Note de la tâche").assertExists()
        regle.onNodeWithText(fr("Mode test : voici ce que j'écrirais à la fin de la note, sans toucher à ton texte.")).assertExists()
        regle.onNodeWithText("--- Magnum P.A. ---", substring = true).assertExists()
        assertEquals(emptyList<String>(), nuage.fichesEcrites)

        // Un devis lu, en entier.
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Martin Couverture").performScrollTo().performClick()
        regle.onNodeWithText("Total TTC").assertExists()
        regle.onNodeWithText("8 420 € TTC").assertExists()
        regle.onNodeWithText("Acompte de 30 %.").assertExists()
        regle.onNodeWithText("La dépose n'apparaît pas.", substring = true).assertExists()
        regle.onNodeWithText("Montants relevés par l'IA, à vérifier sur le PDF.").assertExists()
    }

    @Test
    fun `quand Claude refuse la clé, l'accueil dit quoi faire et rien ne change`() {
        brancher()
        preferences.annonceFaite = true
        claude.habituelle = FauxClaude.erreur(401, "authentication_error", "clé refusée")
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Claude refuse ta clé").assertIsDisplayed()
        regle.onNodeWithText("Je n'ai rien pu préparer, et rien n'a changé. Vérifie ta clé dans les réglages.").assertIsDisplayed()
        regle.onNodeWithText("Voir ma clé").performClick()
        // Une clé est déjà là : on va droit à son écran, sans repasser par l'annonce.
        regle.onNodeWithText("Une clé est enregistrée").assertIsDisplayed()
        regle.onNodeWithText("Effacer la clé").assertExists()
    }

    @Test
    fun `dans les réglages, le modèle et les limites se changent, et quitter le mode test demande confirmation`() {
        brancher()
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Intelligence artificielle").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Enregistrée").assertExists()
        regle.onNodeWithText("Version d'origine").assertExists()
        regle.onNodeWithText("Sonnet 5.6").performScrollTo().performClick()
        regle.onNodeWithText("Plus rapide et vingt fois moins cher, moins fin.").assertIsDisplayed()
        regle.onNodeWithText("Haiku 5.5").performClick()
        regle.onNodeWithText("Haiku 5.5").assertExists()
        assertEquals(Modele.HAIKU, preferences.modele)

        regle.onNodeWithText("30 au plus").performScrollTo().performClick()
        regle.onNodeWithText("10 appels").performClick()
        // Depuis l'étape 4, la même ligne dit aussi quand je repasse.
        regle.onNodeWithText(fr("Aujourd'hui : 0 appel sur 10."), substring = true).assertExists()
        assertEquals(10, preferences.appelsParJour)

        // Le mode test ne se quitte pas d'un seul geste.
        regle.onNodeWithText("Mode test").performScrollTo().performClick()
        regle.onNodeWithText(fr("Quitter le mode test ?")).assertIsDisplayed()
        regle.onNodeWithText("Rester en mode test").performClick()
        regle.onNodeWithText("Je montre ce que j'écrirais, sans toucher aux notes.").assertExists()
        assertTrue(preferences.modeTest)
        assertEquals(emptyList<String>(), nuage.fichesEcrites)

        regle.onNodeWithText("Mode test").performScrollTo().performClick()
        regle.onNodeWithText("Écrire dans les notes").performClick()
        regle.onNodeWithText("J'écris mon bloc à la fin de la note de tes tâches.").assertExists()
        assertFalse(preferences.modeTest)
        // La tâche reliée reçoit mon bloc, avec ses liens ; l'autre n'est pas touchée.
        assertEquals(listOf("a.ics"), nuage.fichesEcrites)
    }

    @Test
    fun `les consignes se changent, et le texte d'origine revient d'un geste`() {
        brancher()
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Consignes").performScrollTo().performClick()
        regle.onNodeWithText("Tu aides un artisan à suivre sa paperasse.", substring = true).assertExists()
        regle.onNodeWithText(fr("Elles ne changent ni le mode test, ni mes règles : je n'envoie rien et je n'invente rien.")).assertExists()
        regle.onNodeWithContentDescription("Consignes").performTextReplacement("Je suis menuisier. Signature : L'atelier.")
        regle.onNodeWithText("Enregistrer").performScrollTo().performClick()
        regle.onNodeWithText("Consignes enregistrées").assertIsDisplayed()
        assertEquals("Je suis menuisier. Signature : L'atelier.", coffre.lire(CoffreFort.CONSIGNES))
        regle.onNodeWithText("Personnalisées").assertExists()

        regle.onNodeWithText("Consignes").performScrollTo().performClick()
        // « Remettre le texte d'origine » remplit le champ ; rien n'est perdu tant que ce n'est pas enregistré.
        regle.onNodeWithText("Remettre le texte d'origine").performScrollTo().performClick()
        regle.onNodeWithText("Tu aides un artisan à suivre sa paperasse.", substring = true).assertExists()
        assertEquals("Je suis menuisier. Signature : L'atelier.", coffre.lire(CoffreFort.CONSIGNES))
        regle.onNodeWithText("Enregistrer").performScrollTo().performClick()
        regle.onNodeWithText("Version d'origine").assertExists()
        assertNull(coffre.lire(CoffreFort.CONSIGNES))
    }
}
