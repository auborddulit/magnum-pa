package io.github.auborddulit.magnumpa

import android.net.Uri
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.liens.Regles
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.mail.Jointe
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud.Companion.fiche
import io.github.auborddulit.magnumpa.passage.Verrou
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Les gestes de l'étape 2 : relier, écarter, ranger, ouvrir. Face à deux faux serveurs ; toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class TachesViewModelEtape2Test {
    private val nuage = FauxNextcloud()
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val stock = Essais.stock(base, coffre)
    private val suivis = Essais.suivis(base, coffre)
    private var heure = 10 * Enquete.JOUR
    private val tournee = Tournee(coffre, stock, Nextcloud(Dav(nuage.client()))) { heure }
    private val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { 90 }) { System.currentTimeMillis() + heure - 10 * Enquete.JOUR }
    /** Ce que le sélecteur de fichiers ou le partage donnerait pour chaque adresse. */
    private val partages = mutableMapOf<Uri, Lu>()
    private fun modele(verrou: Verrou = Verrou()) = TachesViewModel(
        Essais.app, { stock }, { tournee }, Dispatchers.Unconfined, { suivis }, { enquete }, reflexion = {}, lecteur = { partages[it] ?: Lu.Illisible }, verrou = verrou,
    )

    @After fun arreter() { nuage.close(); boite.close(); base.close() }

    private fun brancher(mail: Boolean = true) {
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
        coffre.ecrire(CoffreFort.LISTE, nuage.paperasse.versTexte())
        if (mail) coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        nuage.fiches["a.ics"] = fiche("UID:a", "SUMMARY:Devis toiture de l'atelier")
        nuage.fiches["b.ics"] = fiche("UID:b", "SUMMARY:Assurance du local")
    }

    private fun TachesViewModel.cle(titre: String) = taches!!.first { it.titre.startsWith(titre) }.cle

    private fun desMails(): String {
        val demande = boite.envoye("contact@couverture.example", "Demande de devis toiture", jours = 5)
        boite.recu("contact@couverture.example", "Re: Demande de devis toiture", "Voici le devis.", jours = 2, nom = "Martin Couverture", reponseA = demande, pieces = listOf(Jointe("Devis Martin.pdf", "application/pdf", FauxServeurMail.pdf(3000))))
        return boite.recu("promo@brico.example", "Votre toiture en promotion", jours = 3, nom = "Brico Promo")
    }

    @Test fun `à la première lecture, la boîte compte les mots du titre des tâches sans lien`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        val toiture = m.suivi[m.cle("Devis")]!!
        assertTrue(toiture.aRelier)
        assertEquals(listOf("toiture" to 3, "devis" to 2), toiture.mots.filter { it.mails > 0 }.map { it.mot to it.mails }.sortedByDescending { it.second })
        assertNull(m.annonce)
        assertNull(m.avancement)
        assertFalse(m.enCours)
        assertFalse(boite.marques())
    }

    @Test fun `une boîte ajoutée pendant un passage est lue juste après`() {
        brancher(mail = false)
        desMails()
        val verrou = Verrou()
        val m = modele(verrou).apply { ouverture() }
        // Un passage automatique est en cours : il a commencé sans la boîte.
        assertTrue(verrou.prendre())
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        m.relancer()
        assertEquals(0L, m.suivi[m.cle("Devis")]?.cherche ?: 0L)
        verrou.rendre()
        verrou.faits.value++
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        assertTrue(m.suivi[m.cle("Devis")]!!.cherche > 0)
    }

    @Test fun `un mot ajouté s'applique tout de suite, la boîte est relue, et le geste s'annule`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        val cle = m.cle("Devis")
        m.ouvrir(cle)
        m.relier(cle, Lien.Mot("toiture"))
        assertEquals(Annonce.Relie(cle, Lien.Mot("toiture")), m.annonce)
        assertEquals(Liens(mots = setOf("toiture")), m.suivi[cle]!!.liens)
        assertEquals(3, m.mails.size)
        assertEquals(2, Regles.conversations(m.mails).size)
        assertEquals(1, m.suivi[cle]!!.jointes)
        assertEquals(listOf("contact@couverture.example", "promo@brico.example"), m.suivi[cle]!!.autres.map { it.qui.adresse })
        assertTrue(m.enRecherche.isEmpty())

        m.annuler(m.annonce!!)
        assertTrue(m.suivi[cle]!!.aRelier)
        assertEquals(emptyList<String>(), m.suivi[cle]!!.mails)
        assertTrue(m.mails.isEmpty())
    }

    @Test fun `rattacher un contact resserre les mails liés à lui`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        val cle = m.cle("Devis")
        m.ouvrir(cle)
        m.relier(cle, Lien.Mot("toiture"))
        m.relier(cle, Lien.Contact("contact@couverture.example"))
        assertEquals(2, m.mails.size)
        assertTrue(m.mails.all { mail -> mail.autres.any { it.adresse == "contact@couverture.example" } })
        // L'autre expéditeur reste proposé.
        assertEquals(listOf("promo@brico.example"), m.suivi[cle]!!.autres.map { it.qui.adresse })
        m.delier(cle, Lien.Contact("contact@couverture.example"))
        assertEquals(Annonce.Delie(cle, Lien.Contact("contact@couverture.example")), m.annonce)
        assertEquals(3, m.mails.size)
    }

    @Test fun `une conversation écartée quitte la tâche sans toucher à la boîte, et se reprend`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        val cle = m.cle("Devis")
        m.ouvrir(cle)
        m.relier(cle, Lien.Mot("toiture"))
        val avant = boite.combien()
        val pub = Regles.conversations(m.mails).first { it.objet.startsWith("Votre toiture") }
        m.ecarter(cle, pub)
        assertTrue(m.annonce is Annonce.Ecartee)
        assertEquals(2, m.mails.size)
        // Elle ne revient pas au passage suivant.
        m.fairePoint()
        assertEquals(2, m.suivi[cle]!!.mails.size)
        assertEquals(Annonce.Relues(2, 2), m.annonce)
        // Rien n'a bougé dans la boîte : ni supprimé, ni déplacé, ni marqué comme lu.
        assertEquals(avant, boite.combien())
        assertFalse(boite.marques())
        assertTrue(boite.commandes().none { it in setOf("STORE", "EXPUNGE", "COPY", "MOVE", "APPEND", "DELETE") })

        m.ecarter(cle, Regles.conversations(m.mails).first())
        m.annuler(m.annonce!!)
        assertEquals(2, m.mails.size)
        assertEquals(1, m.suivi[cle]!!.jointes)
    }

    @Test fun `la boîte propose ce qu'elle connaît de ce qui est écrit`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        m.proposer("co")
        assertNull(m.propositions)
        m.proposer("couverture")
        val p = m.propositions!!
        assertEquals("couverture", p.texte)
        assertEquals(listOf("contact@couverture.example"), p.gens.map { it.qui.adresse })
        assertEquals(listOf("couverture.example"), p.entreprises.map { it.mot })
        assertFalse(m.propose)
        m.fermerLesPropositions()
        assertNull(m.propositions)
    }

    @Test fun `sans boîte mail, un lien se pose quand même et rien n'est cherché`() {
        brancher(mail = false)
        val m = modele().apply { ouverture() }
        val cle = m.cle("Devis")
        m.relier(cle, Lien.Mot("toiture"))
        assertEquals(Liens(mots = setOf("toiture")), m.suivi[cle]!!.liens)
        m.proposer("toiture")
        assertEquals("toiture", m.propositions!!.texte)
        assertNull(m.propositions!!.mot)
        assertTrue(boite.demandes.isEmpty())
        m.fairePoint()
        assertEquals(Annonce.Relues(2, null), m.annonce)
    }

    @Test fun `un fichier importé est rangé dans le dossier de la tâche, puis se rouvre`() {
        brancher(mail = false)
        val m = modele().apply { ouverture() }
        val cle = m.cle("Assurance")
        val octets = FauxServeurMail.pdf(5000)
        val adresse = Uri.parse("content://autre.app/document/1")
        partages[adresse] = Lu.Pret(Document("Courrier assurance.pdf", "application/pdf", octets))
        m.importer(cle, adresse)
        assertEquals(Annonce.Range("Assurance du local"), m.annonce)
        assertNull(m.travail)
        val range = m.suivi[cle]!!.fichiers.single()
        assertEquals("Courrier assurance.pdf", range.nom)
        assertArrayEquals(octets, nuage.fichiers["Assistant-IA/Assurance du local/Courrier assurance.pdf"])
        // Rien d'autre n'a été écrit dans le Nextcloud (règle 3).
        assertTrue(nuage.ecritures.all { "Assistant-IA" in it })

        m.montrer(cle, range)
        val pret = m.aMontrer!!
        assertEquals("application/pdf", pret.type)
        assertArrayEquals(octets, pret.fichier.readBytes())
        assertTrue(pret.fichier.path.startsWith(Essais.app.cacheDir.path))
        m.montre()
        assertNull(m.aMontrer)
    }

    @Test fun `un fichier trop gros ou illisible n'est pas rangé, et c'est dit`() {
        brancher(mail = false)
        val m = modele().apply { ouverture() }
        val cle = m.cle("Assurance")
        val gros = Uri.parse("content://autre.app/document/gros")
        partages[gros] = Lu.TropGros
        m.importer(cle, gros)
        assertEquals(Annonce.Echec(Raison.TROP_GROS), m.annonce)
        m.importer(cle, Uri.parse("content://autre.app/document/inconnu"))
        assertEquals(Annonce.Echec(Raison.ILLISIBLE), m.annonce)
        assertTrue(nuage.ecritures.isEmpty())
        assertTrue(m.suivi[cle]?.fichiers.orEmpty().isEmpty())
    }

    @Test fun `un Nextcloud plein le dit, et la tâche garde ses fichiers d'avant`() {
        brancher(mail = false)
        val m = modele().apply { ouverture() }
        val cle = m.cle("Assurance")
        nuage.plein = true
        m.ranger(cle, Document("Scan.pdf", "application/pdf", FauxServeurMail.pdf()))
        assertEquals(Annonce.EchecNextcloud(Panne.PLUS_DE_PLACE), m.annonce)
        assertTrue(m.suivi[cle]?.fichiers.orEmpty().isEmpty())
    }

    @Test fun `une pièce jointe s'ouvre depuis la boîte, sans rien y marquer`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        val cle = m.cle("Devis")
        m.ouvrir(cle)
        m.relier(cle, Lien.Contact("contact@couverture.example"))
        val mail = m.mails.first { it.pieces.isNotEmpty() }
        m.montrer(mail, mail.pieces.single())
        assertArrayEquals(FauxServeurMail.pdf(3000), m.aMontrer!!.fichier.readBytes())
        assertFalse(boite.marques())
    }

    @Test fun `ouvrir l'app ne relit ni le Nextcloud ni la boîte, même longtemps après`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        m.relier(m.cle("Devis"), Lien.Mot("toiture"))
        m.fairePoint()
        val avant = boite.demandes.size to nuage.recues.size
        m.ouverture()
        heure += 30 * Enquete.JOUR
        m.ouverture()
        // L'app relancée montre ce qu'elle savait, sans rien demander non plus.
        val relancee = modele().apply { ouverture() }
        assertEquals(avant, boite.demandes.size to nuage.recues.size)
        assertEquals(3, relancee.suivi[relancee.cle("Devis")]!!.mails.size)
        assertFalse(relancee.enCours)
        m.fairePoint()
        assertTrue(boite.demandes.size > avant.first)
    }

    @Test fun `une boîte en panne est dite, et les mails liés restent ceux d'avant`() {
        brancher()
        desMails()
        val m = modele().apply { ouverture() }
        val cle = m.cle("Devis")
        m.ouvrir(cle)
        m.relier(cle, Lien.Mot("toiture"))
        coffre.ecrire(CoffreFort.BOITE, boite.compte(motDePasse = "changé").versTexte())
        m.fairePoint()
        assertEquals(PanneMail.IDENTIFIANTS_REFUSES, m.panneBoite)
        assertEquals(3, m.mails.size)
        assertEquals(3, m.suivi[cle]!!.mails.size)
        // L'app relancée le dit encore, sans réessayer.
        val avant = boite.demandes.size
        assertEquals(PanneMail.IDENTIFIANTS_REFUSES, modele().apply { ouverture() }.panneBoite)
        assertEquals(avant, boite.demandes.size)
        // La boîte remise en place : la panne s'efface.
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        m.relancer()
        assertNull(m.panneBoite)
    }

    @Test fun `le compte Nextcloud oublié, les fichiers vus disparaissent et les liens restent`() {
        brancher(mail = false)
        nuage.deposer("Assistant-IA/Assurance du local/Courrier.pdf")
        val m = modele().apply { ouverture() }
        val cle = m.cle("Assurance")
        m.relier(cle, Lien.Mot("assurance"))
        assertEquals(1, m.suivi[cle]!!.fichiers.size)
        coffre.effacer(CoffreFort.COMPTE)
        coffre.effacer(CoffreFort.LISTE)
        coffre.effacer(CoffreFort.REPERE)
        stock.vider()
        m.changement()
        assertNull(m.taches)
        assertEquals(Liens(mots = setOf("assurance")), suivis.lire(cle).liens)
        assertTrue(suivis.lire(cle).fichiers.isEmpty())
    }
}
