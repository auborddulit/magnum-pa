package io.github.auborddulit.magnumpa.taches

import io.github.auborddulit.magnumpa.Essais
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.mail.Jointe
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Releve
import io.github.auborddulit.magnumpa.nextcloud.Dav
import io.github.auborddulit.magnumpa.nextcloud.FauxNextcloud
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** La suite du passage, face à une fausse boîte mail et à un faux Nextcloud. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class EnqueteTest {
    private val nuage = FauxNextcloud()
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val suivis = Essais.suivis(base, coffre)
    private var jours = 90
    private val enquete = Enquete(coffre, suivis, boite.connexion(), Fichiers(Dav(nuage.client())), { jours })

    private val toiture = Essais.tache("toiture", "Devis réfection toiture de l'atelier")
    private val assurance = Essais.tache("assurance", "Assurance du local")

    @After fun arreter() { nuage.close(); boite.close(); base.close() }

    private fun brancher(mail: Boolean = true, nextcloud: Boolean = true) {
        if (mail) coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        if (nextcloud) coffre.ecrire(CoffreFort.COMPTE, nuage.compte.versTexte())
    }

    private fun relier(tache: Tache, vararg liens: Lien) = suivis.changer(tache.cle) { s -> s.copy(liens = liens.fold(s.liens) { l, x -> l + x }) }

    @Test fun `une tâche sans lien ne lit aucun mail, la boîte compte seulement les mots de son titre`() {
        brancher()
        boite.recu("n.leroy@assur-pro.example", "Votre assurance", jours = 1)
        boite.recu("n.leroy@assur-pro.example", "Assurance : échéance", jours = 2)
        boite.envoye("n.leroy@assur-pro.example", "Question sur mon assurance", jours = 3)
        assertEquals(Constat(0), enquete.passer(listOf(assurance)))
        val suivi = suivis.lire(assurance.cle)
        assertEquals(listOf(MotCompte("assurance", 3)), suivi.mots)
        assertEquals(emptyList<String>(), suivi.mails)
        assertTrue(suivi.cherche > 0)
        assertFalse(boite.commandes().any { "FETCH" in it })
    }

    @Test fun `une tâche reliée ramène ses mails, leur texte et leurs pièces jointes`() {
        brancher()
        relier(toiture, Lien.Mot("toiture"))
        val demande = boite.envoye("contact@couverture.example", "Demande de devis toiture", jours = 5)
        boite.recu("contact@couverture.example", "Re: Demande de devis toiture", "Voici le devis.", jours = 2, nom = "Martin Couverture", reponseA = demande, pieces = listOf(Jointe("Devis Martin Couverture.pdf", "application/pdf", FauxServeurMail.pdf())))
        boite.recu("toits@sud.example", "Offre toiture", jours = 3, nom = "Toits du Sud")
        boite.recu("promo@brico.example", "Promotions de janvier")
        assertEquals(Constat(3), enquete.passer(listOf(toiture)))
        val suivi = suivis.lire(toiture.cle)
        val mails = suivis.mails(suivi.mails)
        assertEquals(listOf("Re: Demande de devis toiture", "Offre toiture", "Demande de devis toiture"), mails.map { it.objet })
        assertEquals("Voici le devis.", mails[0].texte)
        assertEquals(1, suivi.jointes)
        assertEquals(listOf("contact@couverture.example" to 2, "toits@sud.example" to 1), suivi.autres.map { it.qui.adresse to it.mails })
        assertEquals("Martin Couverture", suivi.autres[0].qui.nom)
        assertEquals("Sent", enquete.envoyes().nom)
        assertFalse(boite.marques())
    }

    @Test fun `avec un contact et un mot, les autres sortent des mails liés mais restent proposés`() {
        brancher()
        relier(toiture, Lien.Mot("toiture"), Lien.Contact("contact@couverture.example"))
        boite.recu("contact@couverture.example", "Devis toiture", jours = 2)
        boite.recu("contact@couverture.example", "Bonne année", jours = 1)
        boite.recu("toits@sud.example", "Offre toiture", jours = 3)
        enquete.passer(listOf(toiture))
        val suivi = suivis.lire(toiture.cle)
        assertEquals(listOf("Devis toiture"), suivis.mails(suivi.mails).map { it.objet })
        assertEquals(listOf("toits@sud.example"), suivi.autres.map { it.qui.adresse })
    }

    @Test fun `une conversation écartée ne revient plus, ni ses réponses`() {
        brancher()
        relier(toiture, Lien.Mot("toiture"))
        val pub = boite.recu("promo@brico.example", "Votre toiture en promotion", jours = 4)
        boite.recu("contact@couverture.example", "Devis toiture", jours = 2)
        enquete.passer(listOf(toiture))
        suivis.changer(toiture.cle) { it.copy(ecartes = setOf(pub)) }
        boite.recu("promo@brico.example", "Re: Votre toiture en promotion", jours = 1, reponseA = pub)
        assertEquals(Constat(1), enquete.passer(listOf(toiture)))
        val suivi = suivis.lire(toiture.cle)
        assertEquals(listOf("Devis toiture"), suivis.mails(suivi.mails).map { it.objet })
        assertEquals(listOf("contact@couverture.example"), suivi.autres.map { it.qui.adresse })
    }

    @Test fun `un mail déjà lu n'est pas relu au passage suivant`() {
        brancher()
        relier(toiture, Lien.Contact("contact@couverture.example"))
        boite.recu("contact@couverture.example", "Devis toiture", jours = 2)
        enquete.passer(listOf(toiture))
        val avant = boite.demandes.count { "BODY" in it }
        assertTrue(avant > 0)
        boite.recu("contact@couverture.example", "Relance", jours = 1)
        enquete.passer(listOf(toiture))
        assertEquals(2, suivis.lire(toiture.cle).mails.size)
        // Un seul nouveau mail : son texte est lu une fois (texte et plan), pas celui de l'ancien.
        assertTrue(boite.demandes.count { "BODY" in it } < 2 * avant + 2)
    }

    @Test fun `la période de recherche se règle`() {
        brancher()
        relier(toiture, Lien.Contact("contact@couverture.example"))
        boite.recu("contact@couverture.example", "Récent", jours = 10)
        boite.recu("contact@couverture.example", "Ancien", jours = 60)
        jours = 30
        enquete.passer(listOf(toiture))
        assertEquals(1, suivis.lire(toiture.cle).mails.size)
        jours = 90
        enquete.passer(listOf(toiture))
        assertEquals(2, suivis.lire(toiture.cle).mails.size)
    }

    @Test fun `sans boîte mail, seuls les fichiers sont lus`() {
        brancher(mail = false)
        nuage.deposer("Assistant-IA/Assurance du local/Courrier.pdf")
        relier(assurance, Lien.Mot("assurance"))
        assertEquals(Constat(0), enquete.passer(listOf(assurance)))
        assertEquals(listOf("Courrier.pdf"), suivis.lire(assurance.cle).fichiers.map { it.nom })
        assertEquals(0L, suivis.lire(assurance.cle).cherche)
    }

    @Test fun `le passage dit où il en est, tâche par tâche`() {
        brancher()
        val etapes = mutableListOf<Pair<Int, Int>>()
        enquete.passer(listOf(toiture, assurance)) { fait, sur -> etapes += fait to sur }
        assertEquals(listOf(1 to 2, 2 to 2), etapes)
    }

    @Test fun `une boîte en panne laisse chaque tâche dans son dernier état`() {
        brancher()
        relier(toiture, Lien.Contact("contact@couverture.example"))
        boite.recu("contact@couverture.example", "Devis toiture", jours = 2)
        enquete.passer(listOf(toiture))
        val avant = suivis.lire(toiture.cle)
        coffre.ecrire(CoffreFort.BOITE, boite.compte(motDePasse = "changé").versTexte())
        assertEquals(Constat(0, mail = PanneMail.IDENTIFIANTS_REFUSES), enquete.passer(listOf(toiture)))
        assertEquals(avant, suivis.lire(toiture.cle))
        assertEquals(1, suivis.mails(avant.mails).size)
    }

    @Test fun `une recherche refusée pour une tâche ne prive pas les autres de leurs mails`() {
        brancher()
        relier(toiture, Lien.Mot("toiture"))
        relier(assurance, Lien.Mot("assurance"))
        boite.recu("contact@couverture.example", "Devis toiture", jours = 2)
        boite.recu("n.leroy@assur-pro.example", "Votre assurance", jours = 1)
        boite.refus = "toiture"
        assertEquals(Constat(1, mail = PanneMail.RECHERCHE_REFUSEE, ratees = setOf(toiture.cle)), enquete.passer(listOf(toiture, assurance)))
        assertEquals(1, suivis.lire(assurance.cle).mails.size)
        assertEquals(0L, suivis.lire(toiture.cle).cherche)
    }

    @Test fun `une liaison coupée pendant une tâche reprend à la suivante`() {
        brancher()
        relier(toiture, Lien.Mot("toiture"))
        relier(assurance, Lien.Mot("assurance"))
        boite.recu("n.leroy@assur-pro.example", "Votre assurance", jours = 1)
        boite.coupure = "toiture"
        val constat = enquete.passer(listOf(toiture, assurance))
        assertEquals(Constat(1, mail = PanneMail.SERVEUR_MUET, ratees = setOf(toiture.cle)), constat)
        assertFalse(constat.bloque)
        assertEquals(1, suivis.lire(assurance.cle).mails.size)
    }

    @Test fun `une boîte qui coupe sans cesse n'est pas relancée sans fin`() {
        brancher()
        val taches = (1..6).map { Essais.tache("t$it", "Dossier numéro $it") }
        taches.forEach { relier(it, Lien.Mot("facture")) }
        boite.recu("n.leroy@assur-pro.example", "Votre facture", jours = 1)
        boite.coupure = "facture"
        assertEquals(taches.map { it.cle }.toSet(), enquete.passer(taches).ratees)
        assertEquals(2, boite.demandes.count { "facture" in it })
    }

    @Test fun `un Nextcloud en panne n'empêche pas de lire la boîte`() {
        brancher()
        coffre.ecrire(CoffreFort.COMPTE, nuage.compte.copy(motDePasse = "changé").versTexte())
        relier(toiture, Lien.Contact("contact@couverture.example"))
        boite.recu("contact@couverture.example", "Devis toiture")
        assertEquals(Constat(1, fichiers = Panne.IDENTIFIANTS_REFUSES), enquete.passer(listOf(toiture)))
    }

    @Test fun `le dossier d'une tâche montre ce qui y est déposé, et ne change plus si la tâche est renommée`() {
        brancher(mail = false)
        nuage.deposer("Assistant-IA/Devis réfection toiture de l'atelier/Devis Martin.pdf", ByteArray(4000))
        enquete.passer(listOf(toiture))
        assertEquals("Devis réfection toiture de l'atelier", suivis.lire(toiture.cle).dossier)
        val renommee = toiture.copy(titre = "Toiture : choisir le couvreur")
        nuage.deposer("Assistant-IA/Devis réfection toiture de l'atelier/Devis Toits du Sud.pdf")
        enquete.passer(listOf(renommee))
        assertEquals(listOf("Devis Martin.pdf", "Devis Toits du Sud.pdf"), suivis.lire(toiture.cle).fichiers.map { it.nom }.sorted())
        assertEquals("Devis réfection toiture de l'atelier", enquete.dossierDe(renommee))
        assertTrue(nuage.ecritures.isEmpty())
    }

    @Test fun `deux tâches du même titre n'ont pas le même dossier`() {
        brancher(mail = false)
        val jumelle = Essais.tache("autre", "Assurance du local")
        val octets = FauxServeurMail.pdf()
        assertEquals(Resultat.Reussi("Assurance du local" to "Courrier.pdf"), enquete.ranger(assurance, "Courrier.pdf", octets, "application/pdf"))
        assertEquals(Resultat.Reussi("Assurance du local 2" to "Courrier.pdf"), enquete.ranger(jumelle, "Courrier.pdf", octets, "application/pdf"))
        assertEquals(listOf("Courrier.pdf"), suivis.lire(jumelle.cle).fichiers.map { it.nom })
    }

    @Test fun `un fichier importé se range, s'affiche et se rouvre`() {
        brancher(mail = false)
        val octets = FauxServeurMail.pdf(5000)
        assertEquals(Resultat.Reussi("Assurance du local" to "Courrier assurance.pdf"), enquete.ranger(assurance, "Courrier assurance.pdf", octets, "application/pdf"))
        assertEquals(Resultat.Reussi("Assurance du local" to "Courrier assurance 2.pdf"), enquete.ranger(assurance, "Courrier assurance.pdf", octets, "application/pdf"))
        assertEquals(listOf("Courrier assurance 2.pdf", "Courrier assurance.pdf"), suivis.lire(assurance.cle).fichiers.map { it.nom }.sorted())
        assertArrayEquals(octets, (enquete.fichier(assurance, "Courrier assurance.pdf") as Resultat.Reussi).valeur)
        assertTrue(nuage.ecritures.all { it.substringAfter(' ').startsWith("Assistant-IA/Assurance du local") || it == "MKCOL Assistant-IA/" })
    }

    @Test fun `une pièce jointe se rouvre depuis la boîte, sans rien y marquer`() {
        brancher()
        relier(toiture, Lien.Contact("contact@couverture.example"))
        val devis = FauxServeurMail.pdf(6000)
        boite.recu("contact@couverture.example", "Devis toiture", pieces = listOf(Jointe("Devis.pdf", "application/pdf", devis)))
        enquete.passer(listOf(toiture))
        val mail = suivis.mails(suivis.lire(toiture.cle).mails).single()
        assertArrayEquals(devis, (enquete.piece(mail, mail.pieces.single()) as Releve.Reussi).valeur)
        assertFalse(boite.marques())
    }

    @Test fun `un mail archivé est lié à sa tâche, et sa pièce jointe se rouvre`() {
        brancher()
        relier(toiture, Lien.Mot("toiture"))
        val devis = FauxServeurMail.pdf(6000)
        boite.recu("contact@couverture.example", "Devis toiture", pieces = listOf(Jointe("Devis.pdf", "application/pdf", devis)), dossier = "Archives")
        assertEquals(Constat(1), enquete.passer(listOf(toiture)))
        val mail = suivis.mails(suivis.lire(toiture.cle).mails).single()
        assertEquals("Archives", mail.dossier)
        assertArrayEquals(devis, (enquete.piece(mail, mail.pieces.single()) as Releve.Reussi).valeur)
        assertFalse(boite.marques())
    }

    @Test fun `la boîte propose des personnes, leur entreprise et le mot écrit`() {
        brancher()
        boite.recu("n.leroy@assur-pro.example", "Votre contrat d'assurance", jours = 1, nom = "Assur Pro · Nadia Leroy")
        boite.recu("sinistres@assur-pro.example", "Votre déclaration", jours = 20, nom = "Assur Pro · Service sinistres")
        boite.recu("paul.assureur@gmail.com", "Bonjour", jours = 3, nom = "Paul")
        val propositions = (enquete.proposer("assur") as Releve.Reussi).valeur
        assertEquals(listOf("n.leroy@assur-pro.example", "paul.assureur@gmail.com", "sinistres@assur-pro.example"), propositions.gens.map { it.qui.adresse })
        // Jamais un domaine partagé par tout le monde.
        assertEquals(listOf(MotCompte("assur-pro.example", 2)), propositions.entreprises)
        assertEquals(1, propositions.mot)
        assertNull((enquete.proposer("n.leroy@assur-pro.example") as Releve.Reussi).valeur.mot)
    }

    @Test fun `sans boîte ni Nextcloud, rien n'est demandé à personne`() {
        relier(toiture, Lien.Mot("toiture"))
        assertEquals(Constat(), enquete.passer(listOf(toiture)))
        assertTrue(boite.demandes.isEmpty())
        assertTrue(nuage.recues.isEmpty())
        assertEquals(Liens(mots = setOf("toiture")), suivis.lire(toiture.cle).liens)
    }
}
