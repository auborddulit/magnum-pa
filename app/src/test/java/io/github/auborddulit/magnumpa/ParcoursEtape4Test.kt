package io.github.auborddulit.magnumpa

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performSemanticsAction
import org.robolectric.Shadows.shadowOf
import java.time.DayOfWeek
import io.github.auborddulit.magnumpa.passage.Verrou
import io.github.auborddulit.magnumpa.passage.Ronde
import io.github.auborddulit.magnumpa.passage.Fin
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsSelected
import android.Manifest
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
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Envoyes
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.Dispatchers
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
    private val preferences = Preferences(Essais.app)
    private val verrou = Verrou()
    /** Le nombre de fois où l'app a demandé à Android de prévoir les passages autrement. */
    private var planifie = 0
    /** Les pages que l'utilisateur a demandé à voir dans son navigateur. */
    private val ouvertes = mutableListOf<String>()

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
        // Dans les parcours du dépôt, « Me prévenir » a déjà été proposé.
        preferences.prevenirPropose = true
        claude.file += FauxClaude.message(FauxClaude.point(brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture", "Bonjour,\n\nJ'accepte votre devis.\n\nCordialement,"))))
    }

    private fun assistant() = Assistant(
        coffre, suivis, preferences, { TextesDeLAssistant("Consignes d'origine.", "À qui dois-je écrire ?", "Relie le contact.") },
        client = claude.claude(), imap = boite.connexion(), fichiers = Fichiers(Dav(nuage.client())), nextcloud = nextcloud,
        pagesDe = { 2 }, alleger = { octets, type -> Image(octets, type) },
    )

    private fun lancer() {
        val compte = Essais.compte(coffre, stock, nuage)
        val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { preferences.periode })
        val assistant = assistant()
        val taches = TachesViewModel(
            Essais.app, { stock }, { Tournee(coffre, stock, nextcloud) }, Dispatchers.Unconfined, { suivis }, { enquete },
            reflexion = {}, assistant = { assistant }, preferences = preferences, patience = {}, verrou = verrou,
        )
        val modeleBoite = BoiteViewModel(Essais.app, coffre, { suivis }, boite.connexion()::tester, Dispatchers.Unconfined)
        val ia = IaViewModel(Essais.app, coffre, claude.claude()::tester, Dispatchers.Unconfined)
        regle.setContent { AppMagnumPA(preferences, compte, taches, ouvrir = { _, page -> ouvertes += page; true }, boite = modeleBoite, ia = ia, planifier = { planifie++ }) }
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
        regle.onNodeWithText("Rien n'est envoyé. Tu l'envoies depuis ton app de mail.").assertExists()
        regle.onNodeWithText("Copier le texte").assertExists()
        regle.onNodeWithText("Déposer dans Brouillons").performScrollTo().performClick()

        regle.onNodeWithText(fr("Déposé dans « Drafts » · ${FauxServeurMail.ADRESSE}")).assertIsDisplayed()
        regle.onNodeWithText("Aujourd'hui à", substring = true).assertExists()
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
        regle.onNodeWithText("Aujourd'hui à", substring = true).assertExists()
        assertEquals(1, boite.combien("Drafts"))
    }

    private fun h(heure: Int) = "$heure\u00A0h"

    @Test
    fun `après le premier point, je dis quand je repasse et je propose de prévenir, une seule fois`() {
        brancher()
        preferences.prevenirPropose = false
        preferences.annonceFaite = false
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Continuer").performClick()
        regle.onNodeWithText("Je repasse le lundi vers ${h(12)}").assertIsDisplayed()
        regle.onNodeWithText("Je referai le point des tâches qui ont bougé, sans que tu ouvres l'app.").assertIsDisplayed()
        regle.onNodeWithText("jamais un nom, jamais un objet de mail", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Plus tard").performClick()
        regle.onNodeWithText("Je repasse le lundi vers ${h(12)}").assertDoesNotExist()
        assertTrue(preferences.prevenirPropose)
        assertFalse(preferences.prevenir)

        // Un autre point ne repose pas la question.
        nuage.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Budget : 10 000 € au plus.")
        nuage.repere = "repere-2"
        claude.file += FauxClaude.message(FauxClaude.point("Le budget a changé."))
        regle.onNodeWithContentDescription("Faire le point").performClick()
        assertEquals(2, claude.demandes.size)
        regle.onNodeWithText("Je repasse le lundi vers ${h(12)}").assertDoesNotExist()
    }

    @Test
    fun `« Me prévenir » retient mon accord quand Android l'a donné`() {
        shadowOf(Essais.app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        brancher()
        preferences.prevenirPropose = false
        preferences.annonceFaite = false
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Continuer").performClick()
        regle.onNodeWithText("Me prévenir").performClick()
        assertTrue(preferences.prevenirPropose)
        assertTrue(preferences.prevenir)
        // Les réglages le montrent, et permettent de revenir en arrière.
        regle.onNodeWithContentDescription("Réglages").performClick()
        // Le bandeau du point recouvre encore le bas de l'écran : le geste est fait sur la ligne elle-même.
        regle.onNodeWithText("Une notification par passage, avec des chiffres seulement.", substring = true).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertFalse(preferences.prevenir)
    }

    @Test
    fun `les réglages disent quand je passe, et le rythme, le jour et l'heure se changent d'un geste`() {
        brancher()
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Quand je passe").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Le lundi vers ${h(12)}").assertExists()
        regle.onNodeWithText("Prochain passage", substring = true).assertExists()
        regle.onNodeWithText("Quand je passe").performClick()
        regle.onNodeWithText(fr("Quand dois-je passer ?")).assertIsDisplayed()
        regle.onNodeWithText("L'heure est approximative : Android choisit le bon moment, avec du réseau.".let(::fr)).assertExists()

        // Le jour : sept jetons, celui du lundi retenu.
        regle.onNodeWithContentDescription("lundi").assertIsSelected()
        regle.onNodeWithContentDescription("vendredi").performClick()
        assertEquals(DayOfWeek.FRIDAY, preferences.jour)
        regle.onNodeWithContentDescription(h(18)).performClick()
        assertEquals(18, preferences.heure)
        assertEquals(2, planifie)

        // Chaque jour : plus de jour à choisir.
        regle.onNodeWithText("Chaque jour").performClick()
        assertEquals(Rythme.JOUR, preferences.rythme)
        regle.onNodeWithContentDescription("vendredi").assertDoesNotExist()
        // Une heure hors des six proposées.
        regle.onNodeWithText("Autre…").performClick()
        regle.onNodeWithText(h(6)).performScrollTo().performClick()
        regle.onNodeWithContentDescription(h(6)).assertIsSelected()
        assertEquals(6, preferences.heure)

        // Seulement à la main : ni jour ni heure, et plus de passage prévu.
        regle.onNodeWithText(fr("Seulement quand tu touches « Faire le point »")).performClick()
        assertEquals(Rythme.MAIN, preferences.rythme)
        regle.onNodeWithContentDescription(h(6)).assertDoesNotExist()
        assertEquals(5, planifie)
        regle.onNodeWithText("Seulement à la main").assertExists()
        regle.onNodeWithText("Prochain passage", substring = true).assertDoesNotExist()
    }

    @Test
    fun `sans rien qui attende, l'accueil dit quand je repasse`() {
        brancher()
        claude.file.clear()
        claude.file += FauxClaude.message(FauxClaude.point("Rien de neuf. J'attends la réponse du couvreur."))
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Rien à faire pour toi").assertIsDisplayed()
        regle.onNode(hasText("Prochain passage", substring = true) and hasText("vers ${h(12)}.", substring = true)).assertIsDisplayed()
    }

    @Test
    fun `pendant un passage automatique, « Faire le point » patiente, puis l'accueil montre ce qu'il a trouvé`() {
        brancher()
        // Android a lancé un passage, et l'app s'ouvre pendant ce temps.
        assertTrue(verrou.prendre())
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Je suis déjà en train de faire le point. Reviens dans un instant.").assertIsDisplayed()
        assertEquals(0, claude.demandes.size)

        val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { preferences.periode })
        assertEquals(Fin.Fait(questions = 0, brouillons = 1), Ronde(Tournee(coffre, stock, nextcloud), enquete, suivis, assistant(), preferences).passer())
        verrou.rendre()
        verrou.faits.value += 1
        regle.waitUntil(5_000) { regle.onAllNodesWithText("Réponse prête").fetchSemanticsNodes().isNotEmpty() }
        regle.onNodeWithText("Réponse prête").assertIsDisplayed()
        assertEquals(1, claude.demandes.size)
        // Le passage automatique n'a rien déposé : le brouillon attend mon geste.
        assertEquals(0, boite.combien("Drafts"))
    }

    @Test
    fun `ce qui a bloqué un passage sans écran est dit sur l'accueil`() {
        brancher()
        preferences.blocage = "CLE_REFUSEE"
        lancer()
        regle.onNodeWithText("Claude refuse ta clé").assertIsDisplayed()
    }

    private val pageOuest = "https://www.toitures-ouest.example/contact"
    private val pageAnnuaire = "https://annuaire-artisans.example/zinc-ardoise"
    private fun deuxCouvreurs() = FauxClaude.recherche(
        FauxClaude.trouvaille(
            FauxClaude.contact("Toitures de l'Ouest", pageOuest, mail = "contact@toitures-ouest.example", site = "toitures-ouest.example", telephone = "02 99 00 00 01"),
            FauxClaude.contact("Atelier Zinc et Ardoise", pageAnnuaire, site = "zinc-ardoise.example", telephone = "02 99 00 00 02", activite = "Couvreur zingueur", lieu = "Auray", pourquoi = "Pas d'adresse mail affichée, seulement un formulaire."),
        ),
        listOf(pageOuest, pageAnnuaire),
    )

    /** La tâche du devis, ouverte, avec le mot-clé « toiture » en plus de son couvreur. Aucun point n'a été fait. */
    private fun ouvrirLaTache() {
        brancher()
        claude.file.clear()
        suivis.changer(stock.taches().single().cle) { it.copy(liens = it.liens + Lien.Mot("toiture")) }
        // Le premier envoi n'est pas encore accepté : l'ouverture ne fait partir aucun point.
        preferences.annonceFaite = false
        lancer()
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        regle.onNodeWithText("Liens").performScrollTo().performClick()
    }

    @Test
    fun `chercher un contact sur le Web, la première fois, de l'accord jusqu'au contact rattaché`() {
        ouvrirLaTache()
        assertFalse(preferences.rechercheWeb)
        regle.onNodeWithText(fr("Il te manque un contact ?")).performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Je cherche des professionnels pour cette tâche : artisans, fournisseurs, organismes. Jamais de particuliers.".let(::fr)).assertExists()
        regle.onAllNodesWithText("Chercher sur le Web").filterToOne(hasClickAction()).performScrollTo().performClick()

        // La première fois : ce qui sortira du téléphone, ce qui n'en sort pas, ce que ça coûte.
        regle.onNodeWithText("Avant de chercher sur le Web").assertIsDisplayed()
        regle.onNodeWithText("Ce qui sortira du téléphone").assertExists()
        regle.onNodeWithText("le titre de la tâche", substring = true).assertExists()
        regle.onNodeWithText("La note de la tâche, tes mails, tes PDF et tes photos.", substring = true).assertExists()
        regle.onNodeWithText("Environ 10 à 20 centimes par recherche, payés sur ton compte Anthropic. Jamais plus de 5 par jour.").assertExists()
        regle.onNodeWithText("Je te montre la page d'où vient chaque contact. Rien n'est rattaché sans toi.").assertExists()
        assertEquals(0, claude.demandes.size)
        regle.onNodeWithText("J'ai compris, continuer").performScrollTo().performClick()
        assertTrue(preferences.rechercheWeb)

        // La demande, et ce qui partira exactement. Sans demande, rien à chercher.
        regle.onNodeWithText("Dis le métier et le secteur. Pas de nom de personne, pas de numéro de dossier.").assertExists()
        regle.onNodeWithText("Chercher").assertIsNotEnabled()
        regle.onNodeWithContentDescription(fr("Que cherches-tu ?")).performTextInput("Couvreur zinc, 30 km autour de Vannes")
        regle.onNodeWithText("Voici exactement ce qui partira").assertExists()
        regle.onNodeWithText("Devis toiture de l'atelier").assertExists()
        regle.onNodeWithText("toiture").assertExists()
        regle.onNodeWithText("0 recherche sur 5 aujourd'hui.").assertExists()
        assertEquals(0, claude.demandes.size)

        claude.file += deuxCouvreurs()
        regle.onNodeWithText("Chercher").performClick()
        // Ce qui est parti : la demande, le titre, le mot-clé. Ni la note, ni le contact, ni un mail.
        val parti = claude.demandes.single().toString()
        assertTrue("Couvreur zinc, 30 km autour de Vannes" in parti)
        for (interdit in listOf("Budget", "9 000", "contact@couverture.example", "Voici le devis", FauxServeurMail.ADRESSE)) assertFalse(interdit in parti)

        // Retour sur la tâche : les résultats, à vérifier, avec leur source. Rien n'est rattaché.
        regle.onNodeWithText("2 contacts trouvés, à vérifier.").assertIsDisplayed()
        regle.onNodeWithText("Trouvé sur le Web, à vérifier").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Toitures de l'Ouest").assertExists()
        regle.onNodeWithText("Couverture, zinguerie · Vannes").assertExists()
        regle.onNodeWithText("02 99 00 00 01").assertExists()
        regle.onNodeWithText("contact@toitures-ouest.example").assertExists()
        regle.onNodeWithText("zinc-ardoise.example").assertExists()
        regle.onNodeWithText("Pas d'adresse mail affichée, seulement un formulaire.").assertExists()
        regle.onNodeWithText("Je n'ouvre aucun lien moi-même", substring = true).assertExists()
        val cle = stock.taches().single().cle
        assertEquals(setOf("contact@couverture.example"), suivis.lire(cle).liens.contacts)
        // L'app n'a ouvert aucune page : la source s'ouvre au toucher, dans le navigateur du téléphone.
        assertEquals(emptyList<String>(), ouvertes)
        regle.onNodeWithText("toitures-ouest.example/contact").performScrollTo().performClick()
        assertEquals(listOf(pageOuest), ouvertes)

        // « Rattacher » : l'adresse rejoint les liens, le bandeau le dit, « Annuler » revient en arrière.
        regle.onNodeWithContentDescription("Rattacher Toitures de l'Ouest").performScrollTo().performClick()
        regle.onNodeWithText("Rattaché · contact@toitures-ouest.example").assertIsDisplayed()
        regle.onNodeWithText("Rattaché").assertExists()
        assertTrue("contact@toitures-ouest.example" in suivis.lire(cle).liens.contacts)
        regle.onNodeWithText("Annuler").performClick()
        assertFalse("contact@toitures-ouest.example" in suivis.lire(cle).liens.contacts)
        regle.onNodeWithContentDescription("Rattacher Toitures de l'Ouest").assertExists()

        // Sans adresse mail affichée : c'est le site qui est rattaché.
        regle.onNodeWithContentDescription("Rattacher Atelier Zinc et Ardoise").performScrollTo().performClick()
        regle.onNodeWithText("Rattaché · zinc-ardoise.example").assertIsDisplayed()
        assertEquals(setOf("zinc-ardoise.example"), suivis.lire(cle).liens.domaines)
        // Une recherche n'écrit rien dans la boîte, et aucun point n'est parti.
        assertEquals(1, claude.demandes.size)
        assertEquals(emptySet<String>(), ecritures() + (boite.commandes() intersect setOf("APPEND")))
    }

    @Test
    fun `une recherche sans résultat sûr le dit, compte, et laisse chercher autre chose`() {
        preferences.rechercheWeb = true
        preferences.recherchesParJour = 3
        ouvrirLaTache()
        regle.onAllNodesWithText("Chercher sur le Web").filterToOne(hasClickAction()).performScrollTo().performClick()
        // L'accord est déjà donné : on arrive droit sur la demande.
        regle.onNodeWithText("Avant de chercher sur le Web").assertDoesNotExist()
        regle.onNodeWithContentDescription(fr("Que cherches-tu ?")).performTextInput("Ardoisier")
        claude.file += FauxClaude.recherche(FauxClaude.trouvaille(FauxClaude.contact("Sans Page", "")), listOf(pageOuest))
        regle.onNodeWithText("Chercher").performClick()
        regle.onNodeWithText("Je n'ai rien trouvé de sûr").assertIsDisplayed()
        regle.onNodeWithText(fr("Aucun résultat avec une page que je peux te montrer. Essaie d'autres mots, ou un secteur plus large. Cette recherche a compté : 1 sur 3 aujourd'hui.")).assertExists()
        regle.onNodeWithText("Sans Page").assertDoesNotExist()

        // Une panne : dite sur place, sans rien compter.
        regle.onNodeWithContentDescription(fr("Que cherches-tu ?")).performTextInput(" zinc")
        regle.onNodeWithText("Je n'ai rien trouvé de sûr").assertDoesNotExist()
        claude.file += FauxClaude.erreur(400, "invalid_request_error", "Web search is not enabled for this organization.")
        regle.onNodeWithText("Chercher").performClick()
        regle.onNodeWithText("Recherche coupée chez Anthropic").assertIsDisplayed()
        regle.onNodeWithText("La recherche sur le Web n'est pas activée sur ton compte Anthropic. Active-la dans la console Anthropic, puis réessaie.").assertExists()
        regle.onNodeWithText("1 recherche sur 3 aujourd'hui.").assertExists()

        // La limite du jour, atteinte entre-temps : rien ne part, le bouton s'éteint, et l'écran dit pourquoi.
        claude.habituelle = deuxCouvreurs()
        val cle = stock.taches().single().cle
        val assistant = assistant()
        repeat(2) { assistant.chercher(stock.taches().single(), "Couvreur") }
        regle.onNodeWithContentDescription(fr("Que cherches-tu ?")).performTextInput(" !")
        val parties = claude.demandes.size
        regle.onNodeWithText("Chercher").performClick()
        regle.onNodeWithText("Recherches du jour terminées").assertIsDisplayed()
        regle.onNodeWithText("Tu as fait tes 3 recherches d'aujourd'hui. Reviens demain, ou change la limite dans les réglages.").assertExists()
        regle.onNodeWithText("Chercher").assertIsNotEnabled()
        assertEquals(parties, claude.demandes.size)
        assertEquals(3, assistant.recherchesDuJour())
        assertEquals("Couvreur", suivis.lire(cle).recherche?.demande)
    }

    @Test
    fun `dans les réglages, la recherche sur le Web est coupée au départ, et l'allumer demande l'accord`() {
        brancher()
        preferences.annonceFaite = false
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Recherche sur le Web").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Seulement quand tu le demandes, tâche par tâche.", substring = true).assertExists()
        regle.onNodeWithText("Recherches par jour").assertDoesNotExist()
        regle.onNodeWithText("Chercher des contacts", substring = true).performScrollTo().performClick()
        // Rien n'est allumé tant que l'accord n'est pas donné ; revenir en arrière laisse tout coupé.
        regle.onNodeWithText("Avant de chercher sur le Web").assertIsDisplayed()
        assertFalse(preferences.rechercheWeb)
        regle.onNodeWithContentDescription("Retour").performClick()
        assertFalse(preferences.rechercheWeb)

        regle.onNodeWithText("Chercher des contacts", substring = true).performScrollTo().performClick()
        regle.onNodeWithText("J'ai compris, continuer").performScrollTo().performClick()
        assertTrue(preferences.rechercheWeb)
        // De retour dans les réglages, avec les deux limites.
        regle.onNodeWithText("Recherches par jour").performScrollTo().performClick()
        regle.onNodeWithText(fr("Combien de recherches par jour, au plus ?")).assertIsDisplayed()
        regle.onNodeWithText("3 recherches").performClick()
        regle.onNodeWithText("0 recherche sur 3 aujourd'hui.").assertExists()
        assertEquals(3, preferences.recherchesParJour)
        regle.onNodeWithText("Questions au moteur, par recherche").performScrollTo().performClick()
        regle.onNodeWithText("2 questions").performClick()
        regle.onNodeWithText("2 au plus").assertExists()
        assertEquals(2, preferences.requetesParRecherche)

        // La couper est immédiat.
        regle.onNodeWithText("Chercher des contacts", substring = true).performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        assertFalse(preferences.rechercheWeb)
        regle.onNodeWithText("Recherches par jour").assertDoesNotExist()
        assertEquals(0, claude.demandes.size)
    }

    @Test
    fun `sans clé Claude, la recherche sur le Web n'est proposée nulle part`() {
        brancher()
        claude.file.clear()
        coffre.effacer(CoffreFort.CLE_IA)
        lancer()
        // Sans clé, l'accueil est une seule liste.
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        regle.onNodeWithText("PDF et photos").assertExists()
        regle.onNodeWithText(fr("Il te manque un contact ?")).assertDoesNotExist()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Recherche sur le Web").assertDoesNotExist()
    }

    @Test
    fun `corriger l'assistant depuis une tâche, puis retirer la remarque`() {
        brancher()
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        regle.onNodeWithText("C'est à toi").assertIsDisplayed()
        regle.onNodeWithText(fr("Un mail est prêt : relis-le, puis dépose-le.")).assertIsDisplayed()
        // La barre est là sans rien chercher. Un début de phrase se touche, la suite s'écrit, et rien ne part avant l'envoi.
        regle.onNodeWithContentDescription("Corrige-moi ou précise…").assertIsDisplayed().performClick()
        regle.onNodeWithText("Je refais le point dès que tu envoies.").assertIsDisplayed()
        regle.onNodeWithText("Attends").performClick()
        regle.onNodeWithContentDescription("Corrige-moi ou précise…").performTextInput("Un autre devis arrive.")
        assertEquals(1, claude.demandes.size)
        claude.file += FauxClaude.message(FauxClaude.point("J'attends le second devis.", attente = "Devis de Toits du Sud", etapes = listOf(FauxClaude.etape("Recevoir les devis", "1 reçu", "en_cours"), FauxClaude.etape("Choisir une offre"))))
        regle.onNodeWithContentDescription("Envoyer la remarque").performClick()
        assertEquals(2, claude.demandes.size)
        assertTrue("Attends. Un autre devis arrive." in claude.donnees())
        // L'état change tout de suite, les étapes suivent, et la remarque reste, avec de quoi la retirer.
        regle.onNodeWithText("On attend une réponse").assertIsDisplayed()
        regle.onNodeWithText("Devis de Toits du Sud. Tu n'as rien à faire.").assertIsDisplayed()
        regle.onNodeWithText("Tes remarques · 1").assertExists()
        regle.onNodeWithText("Recevoir les devis").assertExists()
        regle.onNodeWithText("Retirer").performScrollTo().performClick()
        regle.onNodeWithText("Remarque retirée").assertIsDisplayed()
        regle.onNodeWithText("Tes remarques · 1").assertDoesNotExist()
        // Elle avait compté : le point se refait sans elle.
        assertEquals(3, claude.demandes.size)
        assertFalse("Un autre devis arrive." in claude.donnees())
        // Retour à l'accueil : la tâche est rangée, et rien ne m'attend.
        assertEquals(0, boite.combien("Drafts"))
    }

    @Test
    fun `les mails d'une tâche se voient et se cherchent depuis son écran, après le point`() {
        brancher()
        boite.recu("contact@couverture.example", "Offre toiture zinc", "Une variante.", jours = 1, nom = "Martin Couverture")
        boite.recu("contact@couverture.example", "Passage sur place", "Je passe jeudi.", jours = 3, nom = "Martin Couverture")
        boite.recu("n.leroy@assur-pro.example", "Votre assurance", "Votre échéance approche.", jours = 1, nom = "Nadia Leroy")
        lancer()
        // Ouvrir l'app, puis la tâche : rien n'est cherché, rien ne part.
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        assertEquals(0, claude.demandes.size)
        regle.onNodeWithText("Je n'ai pas encore cherché.", substring = true).assertExists()
        regle.onNodeWithText("Point pas encore fait").assertIsDisplayed()
        regle.onNodeWithText("Faire le point").performClick()
        assertEquals(1, claude.demandes.size)

        // La section dit ce qui est cherché, montre les deux dernières conversations, et mène aux autres.
        regle.onNodeWithText("Mails · 4 trouvés").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText(fr("Je cherche :")).assertExists()
        regle.onNodeWithText("contact@couverture.example").assertExists()
        regle.onNodeWithText("Offre toiture zinc").assertExists()
        regle.onNodeWithText("Passage sur place").assertDoesNotExist()
        regle.onNodeWithText("Voir les 4 mails").performScrollTo().performClick()
        regle.onNodeWithText("Passage sur place").assertExists()
        regle.onNodeWithContentDescription("Retour").performClick()

        // « + Ajouter » est là, sans passer par « Détails » : la boîte est relue, et la tâche dit qu'elle n'est plus à jour.
        regle.onNodeWithContentDescription("Ajouter un lien").performScrollTo().performClick()
        regle.onNodeWithContentDescription("Un nom, une adresse ou un mot").performTextInput("leroy")
        regle.onNodeWithText("Nadia Leroy").performClick()
        regle.onNodeWithText("Mails · 5 trouvés").assertExists()
        assertEquals(1, claude.demandes.size)
        assertEquals(emptySet<String>(), ecritures())
    }

    @Test
    fun `joindre un fichier de la tâche à un mail qui dit « ci-joint », puis le déposer avec`() {
        brancher()
        claude.file.clear()
        claude.file += FauxClaude.message(FauxClaude.point(brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture", "Bonjour,\n\nVoici ci-joint le devis signé.\n\nCordialement,"))))
        nuage.deposer("Assistant-IA/Devis toiture de l'atelier/Devis signé.pdf", FauxServeurMail.pdf(2500))
        coffre.ecrire(CoffreFort.BROUILLONS, Envoyes(choisi = "Drafts").versTexte())
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        // L'accueil prévient, et ne propose pas de déposer d'un geste un mail incomplet.
        regle.onNodeWithText(fr("Le mail dit « ci-joint », mais rien n'est joint.")).assertIsDisplayed()
        regle.onNodeWithText("Déposer").assertDoesNotExist()
        regle.onNodeWithText("Lire").performClick()
        regle.onNodeWithText("Rien n'est joint pour l'instant").assertExists()
        regle.onNodeWithText("Joindre un fichier").performScrollTo().performClick()
        regle.onNodeWithText("Joindre à ce mail").assertExists()
        regle.onNodeWithText("Un fichier du téléphone est aussi rangé dans la tâche", substring = true).assertExists()
        // Rien n'est coché d'avance.
        regle.onNodeWithText("Ne rien joindre").assertExists()
        regle.onNodeWithText("Devis signé.pdf").performScrollTo().performClick()
        regle.onNodeWithText("Joindre 1 fichier").performScrollTo().performClick()
        regle.onNodeWithText("Pièces jointes · 1").assertExists()
        regle.onNodeWithText("Rien n'est joint pour l'instant").assertDoesNotExist()
        regle.onNodeWithText("Déposer avec 1 pièce jointe").performScrollTo().performClick()
        regle.onNodeWithText("Déposé avec 1 pièce jointe").assertExists()
        val parties = boite.contenu("Drafts").single().first.content as jakarta.mail.Multipart
        assertEquals(2, parties.count)
        assertEquals(FauxServeurMail.pdf(2500).toList(), parties.getBodyPart(1).inputStream.readBytes().toList())
        assertEquals(emptySet<String>(), ecritures())
    }
}
