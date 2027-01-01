package io.github.auborddulit.magnumpa

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.mail.CompteMail
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.mail.Jointe
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertArrayEquals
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
 * Le parcours de l'étape 2, geste par geste, face à une fausse boîte mail et à un faux Nextcloud :
 * ajouter la boîte, relier une tâche, lire une conversation, l'écarter, ranger un fichier partagé.
 * Toutes les données sont fictives.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
class ParcoursEtape2Test {
    @get:Rule val regle = createComposeRule()

    private val nuage = FauxNextcloud()
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val suivis = Essais.suivis(base, coffre)
    private val nextcloud = Nextcloud(Dav(nuage.client()))

    /** La clé de la tâche « Devis toiture de l'atelier », telle que l'app la calcule en lisant la liste. */
    private fun cleDuDevis(): String {
        Tournee(coffre, stock, nextcloud).relire()
        return stock.taches().first { it.titre.startsWith("Devis") }.cle
    }

    /** Ce qu'une autre app partage, et ce que sa lecture donnerait. */
    private var partage by mutableStateOf<Uri?>(null)
    private val partages = mutableMapOf<Uri, Lu>()
    /** Les fichiers confiés au lecteur du téléphone. */
    private val montres = mutableListOf<Ouvrable>()

    @After fun arreter() { nuage.close(); boite.close(); base.close() }

    private fun fr(texte: String) = texte.replace("« ", "«\u00A0").replace(" »", "\u00A0»").replace(" ?", "\u00A0?").replace(" :", "\u00A0:")

    private fun brancher(mail: Boolean = true) {
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, nuage.paperasse.versTexte())
        if (mail) coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        nuage.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Demander trois devis.")
        nuage.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
    }

    private fun desMails() {
        val demande = boite.envoye("contact@couverture.example", "Demande de devis toiture", "Bonjour, pouvez-vous chiffrer la toiture ?", jours = 5)
        boite.recu(
            "contact@couverture.example", "Re: Demande de devis toiture", "Voici le devis.", jours = 2, nom = "Martin Couverture",
            reponseA = demande, pieces = listOf(Jointe("Devis Martin.pdf", "application/pdf", FauxServeurMail.pdf(3000))),
        )
        boite.recu("promo@brico.example", "Votre toiture en promotion", "Profitez-en vite.", jours = 3, nom = "Brico Promo")
    }

    private fun lancer() {
        val compte = Essais.compte(coffre, stock, nuage)
        val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { Preferences(Essais.app).periode })
        val taches = TachesViewModel(
            Essais.app, { stock }, { Tournee(coffre, stock, nextcloud) }, Dispatchers.Unconfined, { suivis }, { enquete },
            reflexion = {}, lecteur = { partages[it] ?: Lu.Illisible },
        )
        val modeleBoite = BoiteViewModel(Essais.app, coffre, { suivis }, boite.connexion()::tester, Dispatchers.Unconfined)
        regle.setContent {
            AppMagnumPA(
                Preferences(Essais.app), compte, taches, ouvrir = { _, _ -> true }, boite = modeleBoite,
                partage = partage, source = "FairScan", onPartageFini = { partage = null },
                montrer = { _, ouvrable -> montres += ouvrable; true },
                apercu = { _, adresse -> (partages[adresse] as? Lu.Pret)?.document?.let { Apercu(it.nom, it.type, it.octets.size.toLong()) } },
            )
        }
    }

    @Test
    fun `ajouter la boîte mail depuis l'accueil, puis voir les tâches à relier`() {
        brancher(mail = false)
        desMails()
        lancer()
        regle.onNodeWithText("Ajoute ta boîte mail").assertIsDisplayed()
        regle.onNodeWithText("Ajouter ma boîte mail").performClick()

        // Trois champs ; le serveur est proposé d'après l'adresse.
        regle.onNodeWithContentDescription("Adresse mail").performTextInput(FauxServeurMail.ADRESSE)
        regle.onNodeWithText("imap.exemple.fr").assertExists()
        regle.onNodeWithContentDescription("Mot de passe").performTextInput(FauxServeurMail.MOT_DE_PASSE)
        regle.onNodeWithContentDescription("Serveur IMAP").performTextReplacement("localhost")
        regle.onNodeWithText("Je lis seulement", substring = true).assertExists()
        // Le port de la boîte d'essai se règle dans les réglages avancés.
        regle.onNodeWithText("Réglages avancés").performScrollTo().performClick()
        regle.onNodeWithContentDescription("Port").performScrollTo().performTextReplacement(boite.port.toString())
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()

        regle.onNodeWithText("Connexion réussie · boîte enregistrée").assertIsDisplayed()
        regle.onNodeWithText("Tout marche").assertIsDisplayed()
        // Ce que je vois : de quoi vérifier que la recherche trouve vraiment des mails.
        regle.onNodeWithText("Ce que je vois").assertExists()
        regle.onNodeWithText("Mails sur 90 jours").assertExists()
        regle.onNodeWithText("Je ne regarde jamais la corbeille, les indésirables ni les brouillons.", substring = true).assertExists()
        regle.onNodeWithText(FauxServeurMail.ADRESSE).performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Sent").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Trouvé tout seul.", substring = true).performScrollTo().assertIsDisplayed()
        // Plus aucun champ ici : le mot de passe ne se relit pas.
        regle.onNodeWithContentDescription("Mot de passe").assertDoesNotExist()
        assertEquals(boite.compte(), CompteMail.depuisTexte(coffre.lire(CoffreFort.BOITE)!!))

        // De retour à l'accueil : les tâches sans lien sont en haut, avec les mots que la boîte connaît.
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Ajoute ta boîte mail").assertDoesNotExist()
        regle.onNodeWithText("À relier · 2", substring = true).assertIsDisplayed()
        regle.onNodeWithText("+ toiture · 3 mails").assertIsDisplayed()
        regle.onNodeWithText("+ devis · 2 mails").assertIsDisplayed()
        // Un mot que la boîte ne connaît pas n'est pas proposé.
        regle.onNodeWithText("+ atelier", substring = true).assertDoesNotExist()
        assertEquals(2, regle.onAllNodesWithText("Relier…").fetchSemanticsNodes().size)
        // Du début à la fin, rien n'a été marqué, déplacé ni écrit dans la boîte, ni écrit dans Nextcloud.
        assertFalse(boite.marques())
        assertTrue(boite.commandes().none { it in setOf("SELECT", "STORE", "EXPUNGE", "COPY", "MOVE", "APPEND", "DELETE", "CREATE", "RENAME") })
        assertEquals(setOf("PROPFIND", "REPORT"), nuage.methodes)
    }

    @Test
    fun `un mauvais mot de passe de boîte est dit sous les champs, et rien n'est enregistré`() {
        brancher(mail = false)
        lancer()
        regle.onNodeWithText("Ajouter ma boîte mail").performClick()
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
        regle.onNodeWithText("Il manque quelque chose").assertIsDisplayed()
        regle.onNodeWithContentDescription("Adresse mail").performTextInput(FauxServeurMail.ADRESSE)
        regle.onNodeWithContentDescription("Mot de passe").performTextInput("mauvais")
        regle.onNodeWithContentDescription("Serveur IMAP").performTextReplacement("localhost")
        regle.onNodeWithText("Réglages avancés").performScrollTo().performClick()
        regle.onNodeWithContentDescription("Port").performScrollTo().performTextReplacement(boite.port.toString())
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
        regle.onNodeWithText("Connexion refusée").assertIsDisplayed()
        regle.onNodeWithText("Rien n'a été enregistré.").assertIsDisplayed()
        assertNull(coffre.empreinte(CoffreFort.BOITE))
    }

    @Test
    fun `un mot touché sur l'accueil relie la tâche, puis la tâche montre ses mails et ses PDF`() {
        brancher()
        desMails()
        lancer()
        regle.onNodeWithText("+ toiture · 3 mails").performClick()
        regle.onNodeWithText("Mot-clé ajouté").assertIsDisplayed()
        regle.onNodeWithText("Annuler").assertIsDisplayed()
        // La tâche passe dans « Suivies », avec ce que j'ai trouvé pour elle, écrit en toutes lettres.
        regle.onNodeWithText("À relier · 1").assertIsDisplayed()
        regle.onNodeWithText("Suivies · 1", substring = true).assertIsDisplayed()
        regle.onNodeWithText("3 mails · 1 fichier").assertIsDisplayed()

        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        regle.onNodeWithText("Demander trois devis.").assertIsDisplayed()
        regle.onNodeWithText(fr("« toiture »")).assertIsDisplayed()
        regle.onNodeWithText("3 mails trouvés sur 90 jours.").assertIsDisplayed()
        // Ceux qui ont écrit sur le sujet sont proposés, jamais rattachés d'office.
        regle.onNodeWithText("Ils t'ont écrit là-dessus").assertExists()
        regle.onNodeWithText("Martin Couverture").assertExists()
        regle.onNodeWithText("Brico Promo").assertExists()
        assertEquals(Liens(mots = setOf("toiture")), suivis.tous().values.single { !it.aRelier }.liens)
        // Les pièces jointes et les conversations, la plus récente d'abord.
        regle.onNodeWithText("Devis Martin.pdf").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Reçu de Martin Couverture", substring = true).assertExists()
        regle.onNodeWithText("Demande de devis toiture").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Votre toiture en promotion").assertExists()

        // Rattacher le couvreur : seuls ses mails sur le sujet restent, l'autre expéditeur reste proposé.
        regle.onNodeWithContentDescription("Rattacher Martin Couverture").performScrollTo().performClick()
        regle.onNodeWithText("Contact rattaché").assertIsDisplayed()
        regle.onNodeWithText("contact@couverture.example").assertExists()
        regle.onNodeWithText("Votre toiture en promotion").assertDoesNotExist()
        regle.onNodeWithText("Brico Promo").assertExists()
        regle.onNodeWithText("2 mails trouvés sur 90 jours.").assertExists()

        // Un lien se retire en le touchant ; le bandeau permet d'annuler.
        regle.onNodeWithText("contact@couverture.example").performScrollTo().performClick()
        regle.onNodeWithText("Retirer ce lien").performClick()
        regle.onNodeWithText("Lien retiré").assertIsDisplayed()
        regle.onNodeWithText("Votre toiture en promotion").assertExists()
        regle.onNodeWithText("Annuler").performClick()
        regle.onNodeWithText("Votre toiture en promotion").assertDoesNotExist()
        assertFalse(boite.marques())
    }

    @Test
    fun `une conversation se lit dans l'app, sa pièce jointe s'ouvre, et elle s'écarte sans rien supprimer`() {
        brancher()
        desMails()
        suivis.changer(cleDuDevis()) { it.copy(liens = Liens(mots = setOf("toiture"))) }
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("Devis toiture de l'atelier").performClick()
        regle.onNodeWithText("Demande de devis toiture").performScrollTo().performClick()

        // Du plus ancien au plus récent, en texte.
        regle.onNodeWithText("Bonjour, pouvez-vous chiffrer la toiture ?").assertIsDisplayed()
        regle.onNodeWithText("Toi · ", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Voici le devis.").assertExists()
        regle.onNodeWithText("Martin Couverture · ", substring = true).assertExists()
        regle.onNodeWithText("Devis Martin.pdf").performScrollTo().performClick()
        regle.waitForIdle()
        assertEquals("application/pdf", montres.single().type)
        assertArrayEquals(FauxServeurMail.pdf(3000), montres.single().fichier.readBytes())

        val avant = boite.combien()
        regle.onNodeWithText("Écarter ne supprime rien", substring = true).assertExists()
        regle.onNodeWithText("Écarter cette conversation").performScrollTo().performClick()
        // Retour à la tâche : la conversation n'y est plus, et le geste s'annule.
        regle.onNodeWithText("Conversation écartée").assertIsDisplayed()
        regle.onNodeWithText("Demande de devis toiture").assertDoesNotExist()
        regle.onNodeWithText("Devis Martin.pdf").assertDoesNotExist()
        regle.onNodeWithText("Votre toiture en promotion").assertExists()
        regle.onNodeWithText("Annuler").performClick()
        regle.onNodeWithText("Demande de devis toiture").assertExists()
        // Dans la boîte, rien n'a bougé.
        assertEquals(avant, boite.combien())
        assertFalse(boite.marques())
        assertTrue(boite.commandes().none { it in setOf("SELECT", "STORE", "EXPUNGE", "COPY", "MOVE", "APPEND", "DELETE") })
    }

    @Test
    fun `Relier ouvre « Qui s'en occupe », et la boîte propose une personne, son entreprise et le mot`() {
        brancher()
        desMails()
        lancer()
        regle.onAllNodesWithText("Relier…")[1].performClick()
        regle.onNodeWithText(fr("Qui s'en occupe ?")).assertIsDisplayed()
        regle.onNodeWithContentDescription("Un nom, une adresse ou un mot").performTextInput("couverture")
        regle.onNodeWithText("Dans ta boîte").assertIsDisplayed()
        regle.onNodeWithText("Martin Couverture").assertIsDisplayed()
        regle.onNodeWithText("Tous les mails en @couverture.example · 2 mails").assertIsDisplayed()
        regle.onNodeWithText(fr("Le mot « couverture »")).assertExists()
        regle.onNodeWithText("Toute l'entreprise").performClick()
        regle.onNodeWithText("Entreprise reliée").assertIsDisplayed()
        // La tâche « Assurance du local » est reliée à l'entreprise, et ses deux mails sont trouvés.
        regle.onNodeWithText("À relier · 1").assertIsDisplayed()
        regle.onNodeWithText("2 mails · 1 fichier").assertIsDisplayed()
        // Un domaine partagé par tout le monde n'est jamais proposé.
        regle.onNodeWithText("Relier…").performClick()
        regle.onNodeWithContentDescription("Un nom, une adresse ou un mot").performTextInput("gmail.com")
        regle.onNodeWithText("partagée par trop de monde", substring = true).assertIsDisplayed()
    }

    @Test
    fun `un PDF partagé depuis une autre app se range dans la tâche touchée, puis se rouvre`() {
        brancher(mail = false)
        lancer()
        regle.onNodeWithText("Assurance du local").assertExists()
        val octets = FauxServeurMail.pdf(4000)
        val adresse = Uri.parse("content://autre.app/partage/1")
        partages[adresse] = Lu.Pret(Document("Scan facture.pdf", "application/pdf", octets))
        regle.runOnIdle { partage = adresse }

        regle.onNodeWithText(fr("Pour quelle tâche ?")).assertIsDisplayed()
        regle.onNodeWithText("Scan facture.pdf").assertIsDisplayed()
        regle.onNodeWithText("depuis FairScan", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Tes tâches").assertIsDisplayed()
        regle.onNodeWithText("Touche une tâche", substring = true).assertExists()
        regle.onNodeWithText("Assurance du local").performClick()

        // L'app montre la tâche, avec le fichier et le bandeau qui dit où il est rangé.
        regle.onNodeWithText("Rangé dans Assistant-IA/Assurance du local/").assertIsDisplayed()
        regle.onNodeWithText("Scan facture.pdf").assertExists()
        regle.onNodeWithText("Ajouté par toi", substring = true).assertExists()
        assertArrayEquals(octets, nuage.fichiers["Assistant-IA/Assurance du local/Scan facture.pdf"])
        assertTrue(nuage.ecritures.isNotEmpty() && nuage.ecritures.all { "Assistant-IA" in it })
        assertNull(partage)

        regle.onNodeWithText("Scan facture.pdf").performScrollTo().performClick()
        regle.waitForIdle()
        assertArrayEquals(octets, montres.single().fichier.readBytes())
        // La flèche ramène à l'accueil.
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithContentDescription("Faire le point").assertIsDisplayed()
    }

    @Test
    fun `un partage sans Nextcloud, ou d'un fichier qui n'est ni un PDF ni une photo, le dit et ne range rien`() {
        lancer()
        val adresse = Uri.parse("content://autre.app/partage/2")
        partages[adresse] = Lu.Pret(Document("Scan.pdf", "application/pdf", FauxServeurMail.pdf()))
        regle.runOnIdle { partage = adresse }
        regle.onNodeWithText("Pas encore de liste de tâches").assertIsDisplayed()
        regle.onNodeWithText("Fermer").performClick()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()

        regle.runOnIdle { partage = Uri.parse("content://autre.app/partage/tableur") }
        regle.onNodeWithText("Fichier non pris en charge").assertIsDisplayed()
        regle.onNodeWithText("Je ne range que des PDF et des photos. Rien n'a été rangé.").assertIsDisplayed()
        assertTrue(nuage.ecritures.isEmpty())
    }

    @Test
    fun `Ajouter propose une photo ou un fichier, et dit où ce sera rangé`() {
        brancher(mail = false)
        lancer()
        regle.onNodeWithText("Assurance du local").performClick()
        regle.onNodeWithText("Aucun PDF ni photo").assertExists()
        regle.onNodeWithContentDescription("Ajouter un PDF ou une photo").performClick()
        regle.onNodeWithText("Ajouter à cette tâche").assertIsDisplayed()
        regle.onNodeWithText("Prendre une photo").assertIsDisplayed()
        regle.onNodeWithText("Choisir un fichier").assertIsDisplayed()
        regle.onNodeWithText("Rangé dans Assistant-IA/Assurance du local/, sur ton Nextcloud.").assertIsDisplayed()
    }

    @Test
    fun `les réglages montrent le dossier des PDF, la boîte, et la période de recherche se change`() {
        brancher()
        desMails()
        boite.recu("contact@couverture.example", "Ancien devis de toiture", jours = 60)
        suivis.changer(cleDuDevis()) { it.copy(liens = Liens(mots = setOf("toiture"))) }
        lancer()
        regle.onNodeWithContentDescription("Faire le point").performClick()
        regle.onNodeWithText("4 mails · 1 fichier").assertIsDisplayed()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Dossier des PDF").assertIsDisplayed()
        regle.onNodeWithText("Assistant-IA").assertIsDisplayed()
        regle.onNodeWithText("Je n'écris nulle part ailleurs dans tes fichiers.", substring = true).assertIsDisplayed()
        regle.onNodeWithText(FauxServeurMail.ADRESSE).assertExists()
        // Depuis l'étape 4, les réglages montrent le dossier des brouillons ; celui des envoyés reste sur l'écran de la boîte.
        regle.onNodeWithText("Dossier des brouillons").assertExists()
        regle.onNodeWithText("Dossier des envoyés").assertDoesNotExist()
        regle.onNodeWithText("Période de recherche").performScrollTo().performClick()
        // « 90 jours » est écrit dans la ligne des réglages et, coché, dans le panneau.
        regle.onNode(hasText("90 jours") and isSelectable()).assertIsSelected()
        regle.onNodeWithText("30 jours").performClick()
        regle.onNodeWithText("30 jours").assertExists()
        assertEquals(30, Preferences(Essais.app).periode)
        // Le changement relit la boîte : le mail vieux de deux mois n'est plus lié.
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("3 mails · 1 fichier").assertIsDisplayed()
    }

    @Test
    fun `l'écran de la boîte dit quels dossiers sont regardés`() {
        brancher()
        desMails()
        boite.dossier("Chantiers 2026")
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Dossier des brouillons").performScrollTo().performClick()
        regle.onNodeWithText("Dossiers regardés").performScrollTo().performClick()
        regle.onNodeWithText("Je les lis seulement.").assertExists()
        regle.onNodeWithText("Chantiers 2026").assertExists()
    }

    @Test
    fun `la boîte s'oublie depuis les réglages, et les liens des tâches restent`() {
        brancher()
        desMails()
        val cle = cleDuDevis()
        suivis.changer(cle) { it.copy(liens = Liens(mots = setOf("toiture"))) }
        lancer()
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Dossier des brouillons").performScrollTo().performClick()
        regle.onNodeWithText("Tout marche").assertIsDisplayed()
        // L'écran de la boîte garde les deux dossiers : celui des envoyés, trouvé, et celui des brouillons.
        regle.onNodeWithText("Dossier des envoyés").assertExists()
        regle.onNodeWithText("Sent").assertExists()
        regle.onNodeWithText("Tester de nouveau").performScrollTo().performClick()
        regle.onNodeWithText("Connexion réussie").assertIsDisplayed()
        regle.onNodeWithText("Oublier cette boîte").performScrollTo().performClick()
        regle.onNodeWithText("Les liens de tes tâches restent.", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Oublier").performClick()
        // L'écran redevient celui de l'ajout ; rien n'a été demandé à la boîte pour l'oublier.
        regle.onNodeWithContentDescription("Adresse mail").assertExists()
        assertNull(coffre.empreinte(CoffreFort.BOITE))
        assertEquals(Liens(mots = setOf("toiture")), suivis.lire(cle).liens)
        assertTrue(suivis.lire(cle).mails.isEmpty())
        assertFalse(boite.marques())
    }
}
