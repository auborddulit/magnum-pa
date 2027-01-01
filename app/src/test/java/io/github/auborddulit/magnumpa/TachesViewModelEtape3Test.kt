package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Assistant
import io.github.auborddulit.magnumpa.ia.Bloc
import io.github.auborddulit.magnumpa.ia.FauxClaude
import io.github.auborddulit.magnumpa.ia.Image
import io.github.auborddulit.magnumpa.ia.PanneIa
import io.github.auborddulit.magnumpa.ia.TextesDeLAssistant
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.ICalendrier
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/**
 * Les gestes de l'étape 3 : l'annonce du premier passage, les points, les réponses, les brouillons.
 * Face à un faux service Claude et deux faux serveurs ; toutes les données sont fictives.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TachesViewModelEtape3Test {
    private val claude = FauxClaude()
    private val nuage = FauxNextcloud()
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val suivis = Essais.suivis(base, coffre)
    private val preferences = Preferences(Essais.app)
    private val tournee = Tournee(coffre, stock, Nextcloud(Dav(nuage.client())))
    private val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { 90 })
    private val assistant = Assistant(
        coffre, suivis, preferences, { TextesDeLAssistant("Consignes d'origine.", "À qui dois-je écrire ?", "Relie le contact.") },
        client = claude.claude(), imap = boite.connexion(), fichiers = Fichiers(Dav(nuage.client())), nextcloud = Nextcloud(Dav(nuage.client())),
        pagesDe = { 2 }, alleger = { octets, type -> Image(octets, type) },
    )
    /** Le temps laissé à « Annuler » : l'essai dit quand il est passé. */
    private var porte: CompletableDeferred<Unit>? = null
    private fun modele() = TachesViewModel(
        Essais.app, { stock }, { tournee }, Dispatchers.Unconfined, { suivis }, { enquete }, reflexion = {},
        assistant = { assistant }, preferences = preferences, patience = { porte?.await() },
    )

    @After fun arreter() { claude.close(); nuage.close(); boite.close(); base.close() }

    private fun brancher(cle: Boolean = true, dejaAnnonce: Boolean = true) {
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, nuage.paperasse.versTexte())
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        if (cle) coffre.ecrire(CoffreFort.CLE_IA, FauxClaude.CLE)
        preferences.annonceFaite = dejaAnnonce
        nuage.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier", "DESCRIPTION:Budget : 9 000 € au plus.")
        nuage.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
        val demande = boite.envoye("contact@couverture.example", "Demande de devis toiture", jours = 5)
        boite.recu("contact@couverture.example", "Re: Demande de devis toiture", "Voici le devis.", jours = 2, nom = "Martin Couverture", reponseA = demande)
        boite.recu("n.leroy@assur-pro.example", "Votre assurance", "Votre échéance approche.", jours = 1)
    }

    private fun TachesViewModel.cle(titre: String) = taches!!.first { it.titre.startsWith(titre) }.cle

    /** L'app ouverte, la tâche « Devis toiture » reliée à son couvreur. */
    private fun pret(m: TachesViewModel = modele()): TachesViewModel {
        m.ouverture()
        m.relier(m.cle("Devis"), Lien.Contact("contact@couverture.example"))
        m.annonceDite()
        return m
    }

    private val uneQuestion get() = FauxClaude.message(FauxClaude.point(questions = listOf(FauxClaude.question("Tu acceptes le devis ?", "8 420 € TTC", "Oui", "Non"))))

    @Test fun `sans clé, faire le point relit les tâches et rien ne part vers Claude`() {
        brancher(cle = false)
        val m = pret()
        m.fairePoint()
        assertFalse(m.cleIa)
        // Deux mails sont liés au couvreur ; celui de l'assurance ne l'est à rien.
        assertEquals(Annonce.Relues(2, 2), m.annonce)
        assertNull(m.depart)
        assertEquals(0, claude.chemins.size)
    }

    @Test fun `tant que le premier envoi n'est pas accepté, ouvrir l'app n'appelle jamais Claude`() {
        brancher(dejaAnnonce = false)
        val m = pret()
        m.ouverture()
        assertTrue(m.cleIa)
        assertEquals(0, claude.chemins.size)
        assertNull(m.suivi[m.cle("Devis")]!!.avis)
        assertNull(m.depart)
    }

    @Test fun `le premier passage dit ce qui va partir, et rien ne part sans accord`() {
        brancher(dejaAnnonce = false)
        val m = pret()
        m.fairePoint()
        val depart = m.depart!!
        assertEquals(listOf("Devis toiture de l'atelier"), depart.partantes.map { it.titre })
        assertEquals(listOf("Assurance du local"), depart.sansLien)
        assertNull(m.annonce)
        assertFalse(m.enCours)
        assertEquals(0, claude.demandes.size)

        // « Annuler » : rien ne part, et la question reviendra.
        m.rester()
        assertNull(m.depart)
        assertEquals(0, claude.demandes.size)
        assertFalse(preferences.annonceFaite)
        m.fairePoint()
        assertNotNull(m.depart)

        // « Continuer » : le point se fait, et l'annonce ne revient plus.
        m.partir()
        assertNull(m.depart)
        assertEquals(1, claude.demandes.size)
        assertEquals(Annonce.Points(1), m.annonce)
        assertEquals("Deux devis reçus. Il te reste à choisir.", m.suivi[m.cle("Devis")]!!.avis!!.point)
        assertNull(m.suivi[m.cle("Assurance")]!!.avis)
        assertEquals(1, m.appels)
        assertTrue(preferences.annonceFaite)
        assertFalse(m.enCours)
        assertNull(m.avancement)

        // Rien n'a changé : le passage suivant n'appelle pas Claude.
        m.fairePoint()
        assertNull(m.depart)
        assertEquals(Annonce.Points(0), m.annonce)
        assertEquals(1, claude.demandes.size)
        // Mode test : rien n'a été écrit dans les tâches.
        assertEquals(emptyList<String>(), nuage.fichesEcrites)
    }

    @Test fun `une réponse s'applique tout de suite, puis le point se refait une fois le temps d'annuler passé`() {
        brancher()
        val m = pret()
        claude.file += uneQuestion
        m.fairePoint()
        val cle = m.cle("Devis")
        val question = m.suivi[cle]!!.avis!!.ouvertes.single()
        porte = CompletableDeferred()
        m.repondre(cle, question.id, " Oui ")
        assertEquals(Annonce.Repondu(cle, question.id, "Oui"), m.annonce)
        assertEquals("Oui", m.suivi[cle]!!.avis!!.questions.single().reponse)
        // Toutes les questions sont réglées : « Je prépare la suite… », sans appel tant que « Annuler » est possible.
        assertEquals(setOf(cle), m.enPoint)
        assertEquals(1, claude.demandes.size)

        porte!!.complete(Unit)
        assertEquals(2, claude.demandes.size)
        assertTrue("réponse de l'utilisateur : Oui" in claude.donnees())
        assertTrue(m.enPoint.isEmpty())
        assertEquals(emptyList<String>(), m.suivi[cle]!!.avis!!.questions.map { it.question })
        assertEquals(2, m.appels)
    }

    @Test fun `annuler une réponse la retire, et le point ne se refait pas`() {
        brancher()
        val m = pret()
        claude.file += uneQuestion
        m.fairePoint()
        val cle = m.cle("Devis")
        porte = CompletableDeferred()
        m.repondre(cle, m.suivi[cle]!!.avis!!.ouvertes.single().id, "Non")
        m.annuler(m.annonce!!)
        assertNull(m.suivi[cle]!!.avis!!.questions.single().reponse)
        assertTrue(m.enPoint.isEmpty())
        porte!!.complete(Unit)
        assertEquals(1, claude.demandes.size)
        // Une réponse vide n'est pas une réponse.
        m.repondre(cle, m.suivi[cle]!!.avis!!.ouvertes.single().id, "   ")
        assertNull(m.suivi[cle]!!.avis!!.questions.single().reponse)
    }

    @Test fun `tant qu'une question reste ouverte, répondre à une autre ne rappelle pas Claude`() {
        brancher()
        val m = pret()
        claude.file += FauxClaude.message(FauxClaude.point(questions = listOf(FauxClaude.question("Tu acceptes le devis ?", "", "Oui", "Non"), FauxClaude.question("Pour quand ?"))))
        m.fairePoint()
        val cle = m.cle("Devis")
        val (premiere, seconde) = m.suivi[cle]!!.avis!!.questions
        m.repondre(cle, premiere.id, "Oui")
        assertTrue(m.enPoint.isEmpty())
        assertEquals(1, claude.demandes.size)
        m.repondre(cle, seconde.id, "Avant mars")
        assertEquals(2, claude.demandes.size)
    }

    @Test fun `une clé refusée arrête le passage, et chaque tâche garde son dernier état`() {
        brancher()
        val m = pret()
        m.relier(m.cle("Assurance"), Lien.Contact("n.leroy@assur-pro.example"))
        claude.habituelle = FauxClaude.erreur(401, "authentication_error", "clé refusée")
        m.fairePoint()
        assertEquals(PanneIa.CLE_REFUSEE, m.panneIa)
        // Inutile d'insister avec la tâche suivante : un seul appel est parti.
        assertEquals(1, claude.demandes.size)
        assertEquals(Annonce.Points(0), m.annonce)
        assertTrue(m.suivi.values.all { it.avis == null })
        assertTrue(m.rates.isEmpty())

        // La clé est corrigée dans les réglages : l'encadré s'en va, et le passage suivant reprend tout.
        claude.habituelle = FauxClaude.message(FauxClaude.point())
        m.cleChangee()
        assertNull(m.panneIa)
        m.fairePoint()
        assertEquals(Annonce.Points(2), m.annonce)
    }

    @Test fun `une réponse invalide ne touche que sa tâche, et le passage continue`() {
        brancher()
        val m = pret()
        m.relier(m.cle("Assurance"), Lien.Contact("n.leroy@assur-pro.example"))
        claude.file += FauxClaude.message("""{"point":"Tout va bien.","envoyer":true}""")
        m.fairePoint()
        assertNull(m.panneIa)
        assertEquals(Annonce.Points(1), m.annonce)
        assertEquals(1, m.rates.size)
        assertEquals(PanneIa.REPONSE_INVALIDE, m.rates.values.single())
        val ratee = m.rates.keys.single()
        assertNull(m.suivi[ratee]!!.avis)
        // Au passage suivant, seule la tâche ratée repart.
        m.fairePoint()
        assertEquals(Annonce.Points(1), m.annonce)
        assertTrue(m.rates.isEmpty())
        assertEquals(3, claude.demandes.size)
    }

    @Test fun `des mails trouvés par un mot attendent « Oui, lis-les », qui s'annule`() {
        brancher()
        val m = modele().apply { ouverture() }
        val cle = m.cle("Assurance")
        m.relier(cle, Lien.Mot("assurance"))
        assertTrue(m.suivi[cle]!!.aConfirmer)
        m.fairePoint()
        assertEquals(0, claude.demandes.size)

        porte = CompletableDeferred()
        m.lireTout(cle)
        assertEquals(Annonce.Accepte(cle), m.annonce)
        assertEquals(setOf(cle), m.enPoint)
        m.annuler(m.annonce!!)
        assertTrue(m.suivi[cle]!!.aConfirmer)
        porte!!.complete(Unit)
        assertEquals(0, claude.demandes.size)

        porte = null
        m.lireTout(cle)
        assertEquals(1, claude.demandes.size)
        assertTrue("Votre échéance approche." in claude.donnees())
        // Un nouveau mot ramène d'autres mails : ils sont à revoir avant de partir.
        m.relier(cle, Lien.Mot("local"))
        assertFalse(m.suivi[cle]!!.lisTout)
        assertTrue(m.suivi[cle]!!.touche)
    }

    @Test fun `copier un brouillon le règle, le retoucher le réécrit, et les deux s'annulent`() {
        brancher()
        val m = pret()
        claude.file += FauxClaude.message(FauxClaude.point(brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture", "Bonjour,\n\nMerci pour votre devis.\n\nCordialement,"))))
        m.fairePoint()
        val cle = m.cle("Devis")
        val brouillon = m.suivi[cle]!!.avis!!.brouillons.single()

        m.copie(cle, brouillon.id)
        assertEquals(Annonce.Copie(cle, brouillon.id), m.annonce)
        assertEquals(emptyList<String>(), m.suivi[cle]!!.avis!!.prets.map { it.id })
        m.annuler(m.annonce!!)
        assertEquals(listOf(brouillon.id), m.suivi[cle]!!.avis!!.prets.map { it.id })

        claude.file += FauxClaude.message("""{"objet":"Re: Demande de devis toiture","texte":"Bonjour,\n\nMerci.\n\nCordialement,"}""")
        m.retoucher(cle, brouillon.id, "Réécris ce mail en plus court.", "plus court")
        assertEquals(Annonce.Retouche(cle, brouillon, "plus court"), m.annonce)
        assertEquals("Bonjour,\n\nMerci.\n\nCordialement,", m.suivi[cle]!!.avis!!.brouillons.single().texte)
        assertEquals("contact@couverture.example", m.suivi[cle]!!.avis!!.brouillons.single().destinataire)
        assertNull(m.enRetouche)
        assertEquals(2, m.appels)
        m.annuler(m.annonce!!)
        assertEquals(brouillon, m.suivi[cle]!!.avis!!.brouillons.single())

        // Une retouche ratée laisse le brouillon tel quel, et le bandeau dit pourquoi.
        claude.file += FauxClaude.erreur(529, "overloaded_error", "débordé")
        m.retoucher(cle, brouillon.id, "Réécris ce mail en plus ferme.", "plus ferme")
        assertEquals(Annonce.EchecIa(PanneIa.DEBORDEE), m.annonce)
        assertEquals(brouillon, m.suivi[cle]!!.avis!!.brouillons.single())
    }

    @Test fun `la limite du jour arrête le passage et le dit`() {
        brancher()
        val m = pret()
        preferences.appelsParJour = 10
        repeat(10) { preferences.compterUnAppel(java.time.LocalDate.now().toString()) }
        m.fairePoint()
        assertEquals(PanneIa.LIMITE_DU_JOUR, m.panneIa)
        assertEquals(0, claude.demandes.size)
        assertEquals(10, m.appels)
    }

    @Test fun `hors du mode test, mon bloc suit dans la note de la tâche, sans toucher à son texte`() {
        brancher()
        val m = pret()
        assertEquals(emptyList<String>(), nuage.fichesEcrites)
        // Quitter le mode test : les liens déjà posés sont recopiés dans la note.
        m.changerDeMode(false)
        assertFalse(preferences.modeTest)
        assertEquals(listOf("a.ics"), nuage.fichesEcrites)
        assertEquals("Budget : 9 000 € au plus.\n\n--- Magnum P.A. ---\nLiens : contact@couverture.example\n--- fin Magnum P.A. ---", ICalendrier.note(nuage.fiches["a.ics"]!!))

        // Le point, puis la réponse donnée dans l'app, y sont écrits à leur tour.
        claude.file += FauxClaude.message(FauxClaude.point(questions = listOf(FauxClaude.question("Tu acceptes le devis ?", "", "Oui", "Non"), FauxClaude.question("Pour quand ?"))))
        m.fairePoint()
        val cle = m.cle("Devis")
        assertTrue("1. Tu acceptes le devis ?\n2. Pour quand ?\n--- fin Magnum P.A. ---" in ICalendrier.note(nuage.fiches["a.ics"]!!)!!)
        m.repondre(cle, m.suivi[cle]!!.avis!!.questions.first().id, "Oui")
        val note = ICalendrier.note(nuage.fiches["a.ics"]!!)!!
        assertTrue("1. Tu acceptes le devis ?\n   > Oui\n2. Pour quand ?" in note)
        assertTrue(note.startsWith("Budget : 9 000 € au plus.\n\n${Bloc.DEBUT}\n"))
        // La tâche sans lien ni point n'a pas été touchée, et rien n'a été créé, coché ni supprimé.
        assertTrue(nuage.fichesEcrites.all { it == "a.ics" })
        assertFalse(nuage.recues.any { it.startsWith("DELETE") })
        assertEquals(fiche("UID:b", "SUMMARY:Assurance du local"), nuage.fiches["b.ics"])

        // De retour en mode test, plus rien n'est écrit.
        m.changerDeMode(true)
        val avant = nuage.fichesEcrites.size
        m.relier(cle, Lien.Mot("toiture"))
        m.fairePoint()
        assertEquals(avant, nuage.fichesEcrites.size)
    }

    @Test fun `une réponse écrite à la main dans la note relance le point au passage suivant`() {
        brancher()
        val m = pret()
        m.changerDeMode(false)
        claude.file += uneQuestion
        m.fairePoint()
        assertEquals(1, claude.demandes.size)
        // Depuis son ordinateur, l'utilisateur répond sous la question, dans Nextcloud.
        val fichier = nuage.fiches["a.ics"]!!
        val note = ICalendrier.note(fichier)!!
        nuage.fiches["a.ics"] = ICalendrier.avecNote(fichier, note.replace("1. Tu acceptes le devis ?", "1. Tu acceptes le devis ?\n   > oui, vas-y"), java.time.Instant.now())!!
        nuage.versions["a.ics"] = 99
        nuage.repere += "+"
        m.fairePoint()
        assertEquals(2, claude.demandes.size)
        assertTrue("réponse de l'utilisateur : oui, vas-y" in claude.donnees())
    }

    /** « Devis toiture », reliée, avec un premier point fait, et l'accord donné. */
    private fun avecUnPoint(): TachesViewModel {
        brancher()
        return pret().apply { fairePoint(); annonceDite() }
    }

    @Test fun `ouvrir l'app n'appelle jamais Claude, et dit quelles tâches ont bougé`() {
        brancher()
        val m = pret()
        val cle = m.cle("Devis")
        // Le lien vient d'être posé : la tâche attend « Faire le point ».
        m.ouverture()
        assertEquals(0, claude.demandes.size)
        assertEquals(setOf(cle), m.bougees)
        m.fairePoint()
        assertEquals(1, claude.demandes.size)
        assertTrue(m.bougees.isEmpty())

        // Un lien de plus change ce que l'assistant sait : rien ne part, mais la tâche n'est plus à jour.
        m.relier(cle, Lien.Contact("n.leroy@assur-pro.example"))
        assertEquals(setOf(cle), m.bougees)
        val relancee = modele().apply { ouverture() }
        assertEquals(setOf(cle), relancee.bougees)
        assertEquals(Etat.PAS_A_JOUR, relancee.etat(relancee.taches!!.first { it.cle == cle }, true))
        assertEquals(1, claude.demandes.size)
        relancee.fairePoint()
        assertEquals(2, claude.demandes.size)
        assertTrue(relancee.bougees.isEmpty())
    }

    @Test fun `un réglage changé relit la boîte, sans appeler Claude`() {
        brancher()
        val m = pret()
        val avant = boite.demandes.size
        m.relancer()
        assertTrue(boite.demandes.size > avant)
        assertEquals(0, claude.demandes.size)
    }

    @Test fun `une clé refusée reste dite à l'ouverture, sans être réessayée`() {
        brancher()
        val m = pret()
        claude.habituelle = FauxClaude.erreur(401, "authentication_error", "clé refusée")
        m.fairePoint()
        assertEquals(1, claude.demandes.size)
        assertEquals(PanneIa.CLE_REFUSEE, modele().apply { ouverture() }.panneIa)
        assertEquals(1, claude.demandes.size)
        claude.habituelle = FauxClaude.message(FauxClaude.point())
        m.cleChangee()
        m.fairePoint()
        assertEquals(2, claude.demandes.size)
    }

    @Test fun `une remarque refait le point aussitôt, puis se retire et s'annule`() {
        val m = avecUnPoint()
        val cle = m.cle("Devis")
        m.remarquer(cle, "   ")
        assertEquals(emptyList<String>(), m.suivi[cle]!!.remarques.map { it.texte })
        m.remarquer(cle, "  J'ai déjà payé l'acompte.  ")
        assertEquals(2, claude.demandes.size)
        assertTrue("J'ai déjà payé l'acompte." in claude.donnees())
        val remarque = m.suivi[cle]!!.remarques.single()
        assertEquals("J'ai déjà payé l'acompte.", remarque.texte)
        assertTrue(remarque.prise)
        assertTrue(m.enPoint.isEmpty())

        // « Retirer », puis « Annuler » avant que le point ne reparte : elle revient, et rien n'est appelé.
        porte = CompletableDeferred()
        m.retirer(cle, remarque)
        assertEquals(Annonce.RemarqueRetiree(cle, remarque), m.annonce)
        assertEquals(0, m.suivi[cle]!!.remarques.size)
        m.annuler(m.annonce!!)
        porte!!.complete(Unit)
        assertEquals(listOf(remarque.texte), m.suivi[cle]!!.remarques.map { it.texte })
        assertEquals(2, claude.demandes.size)
    }

    @Test fun `sans l'accord du premier envoi, une remarque est notée et rien ne part`() {
        brancher(dejaAnnonce = false)
        val m = pret()
        m.remarquer(m.cle("Devis"), "Le couvreur est venu.")
        assertEquals(Annonce.RemarqueNotee, m.annonce)
        assertEquals(1, m.suivi[m.cle("Devis")]!!.remarques.size)
        assertEquals(0, claude.demandes.size)
    }

    @Test fun `joindre, retirer, et refuser un mail trop lourd`() {
        brancher()
        val m = pret()
        claude.file += FauxClaude.message(FauxClaude.point(brouillons = listOf(FauxClaude.brouillon("m2", "contact@couverture.example", "Re: Demande de devis toiture", "Bonjour,\n\nCi-joint le devis signé."))))
        m.fairePoint()
        val cle = m.cle("Devis")
        fun brouillon() = m.suivi[cle]!!.avis!!.brouillons.single()
        assertTrue(brouillon().pieceOubliee)
        val piece = io.github.auborddulit.magnumpa.ia.PieceJointe(io.github.auborddulit.magnumpa.ia.Lecture.duDossier("Devis.pdf"), "Devis.pdf", "application/pdf", 2000)
        m.joindre(cle, brouillon().id, listOf(piece))
        assertEquals(listOf(piece), brouillon().pieces)
        assertFalse(brouillon().pieceOubliee)
        m.joindre(cle, brouillon().id, listOf(piece, piece.copy(ref = "autre", taille = Assistant.JOINTES_MAX)))
        assertEquals(Annonce.MailTropLourd, m.annonce)
        assertEquals(listOf(piece), brouillon().pieces)
        m.detacher(cle, brouillon().id, piece)
        assertEquals(emptyList<Any>(), brouillon().pieces)
    }
}
