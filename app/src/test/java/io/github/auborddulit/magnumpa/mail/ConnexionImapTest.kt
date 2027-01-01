package io.github.auborddulit.magnumpa.mail

import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.mail.FauxServeurMail.Companion.JOUR
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Essais face à une fausse boîte mail, sur l'ordinateur. Toutes les données sont fictives. */
class ConnexionImapTest {
    private var faux: FauxServeurMail? = null
    private val depuis = System.currentTimeMillis() - 90 * JOUR

    @After fun arreter() { faux?.close() }

    private fun demarrer(nom: String = "localhost", envoyes: String = "Sent") = FauxServeurMail(nom, envoyes).also { faux = it }

    private fun <T> FauxServeurMail.lire(travail: (BoiteOuverte) -> T): T =
        (connexion().ouvrir(compte(), null, travail) as Releve.Reussi).valeur

    @Test fun `la connexion réussit et trouve le dossier des envoyés`() {
        val f = demarrer()
        f.envoye("contact@couverture.example", "Demande de devis")
        f.dossier("Archives")
        val dossiers = (f.connexion().tester(f.compte()) as Releve.Reussi).valeur
        assertEquals(Dossiers("Sent", listOf("Sent", "Archives")), dossiers.copy(autres = dossiers.autres.filter { it == "Sent" || it == "Archives" }, vue = null))
        // L'essai cherche aussi pour de bon, partout où la recherche ira : une connexion seule ne prouve rien.
        val vue = dossiers.vue!!
        assertEquals(1, vue.mails)
        assertEquals(listOf("INBOX", "Sent", "Archives"), vue.dossiers)
    }

    @Test fun `le dossier des envoyés choisi à la main passe avant celui trouvé tout seul`() {
        val f = demarrer()
        f.dossier("Sent")
        f.dossier("Mes envois")
        assertEquals("Mes envois", (f.connexion().tester(f.compte(), "Mes envois") as Releve.Reussi).valeur.envoyes)
        // Un dossier choisi qui n'existe plus : on revient à celui trouvé tout seul.
        assertEquals("Sent", (f.connexion().tester(f.compte(), "Disparu") as Releve.Reussi).valeur.envoyes)
    }

    @Test fun `sans dossier des envoyés, la boîte se lit quand même`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Votre devis")
        assertNull((f.connexion().tester(f.compte()) as Releve.Reussi).valeur.envoyes)
        assertEquals(1, f.lire { it.chercher(Liens(contacts = setOf("contact@couverture.example")), depuis, 20) }.size)
    }

    @Test fun `un mauvais mot de passe est refusé`() {
        val f = demarrer()
        assertEquals(Releve.Rate(PanneMail.IDENTIFIANTS_REFUSES), f.connexion().tester(f.compte(motDePasse = "faux")))
    }

    @Test fun `le certificat d'un autre serveur est refusé, et le mot de passe ne part pas`() {
        val f = demarrer(nom = "autre.exemple.fr")
        assertEquals(Releve.Rate(PanneMail.CERTIFICAT_REFUSE), f.connexion().tester(f.compte()))
        assertFalse(f.demandes.any { "LOGIN" in it || "AUTHENTICATE" in it })
    }

    @Test fun `un certificat inconnu du téléphone est refusé`() {
        val f = demarrer()
        assertEquals(Releve.Rate(PanneMail.CERTIFICAT_REFUSE), ConnexionImap(null, FauxServeurMail.NOM_DU_CERTIFICAT).tester(f.compte()))
        assertFalse(f.demandes.any { "LOGIN" in it || "AUTHENTICATE" in it })
    }

    @Test fun `un serveur introuvable le dit`() {
        val f = demarrer()
        assertEquals(Releve.Rate(PanneMail.SERVEUR_INTROUVABLE), f.connexion().tester(f.compte(serveur = "serveur-qui-n-existe-pas.invalid")))
    }

    @Test fun `un contact ramène ses mails reçus et ceux qu'on lui a envoyés`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Votre devis", jours = 2, nom = "Martin Couverture")
        f.envoye("contact@couverture.example", "Demande de devis", jours = 5)
        f.recu("promo@brico.example", "Promotions de janvier")
        // Une adresse qui contient l'autre : le serveur la trouve, l'app l'écarte.
        f.recu("faux-contact@couverture.example", "Rien à voir")
        f.envoye("ami@ailleurs.example", "Bonjour")
        val mails = f.lire { it.chercher(Liens(contacts = setOf("contact@couverture.example")), depuis, 20) }
        assertEquals(listOf("Votre devis", "Demande de devis"), mails.map { it.objet })
        assertEquals(listOf(false, true), mails.map { it.envoye })
        assertEquals(Correspondant("Martin Couverture", "contact@couverture.example"), mails[0].de)
        assertEquals(listOf("contact@couverture.example"), mails[1].pour.map { it.adresse })
        assertNull(mails[0].texte)
    }

    @Test fun `une entreprise ramène tous ceux qui écrivent depuis chez elle`() {
        val f = demarrer()
        f.recu("n.leroy@assur-pro.example", "Votre contrat")
        f.recu("sinistres@assur-pro.example", "Votre déclaration", jours = 3)
        f.recu("bob@agence.assur-pro.example", "Rendez-vous", jours = 4)
        f.recu("contact@pasassur-pro.example", "Rien à voir")
        f.envoye("n.leroy@assur-pro.example", "Question", jours = 1)
        val mails = f.lire { it.chercher(Liens(domaines = setOf("assur-pro.example")), depuis, 20) }
        assertEquals(listOf("Votre contrat", "Question", "Votre déclaration", "Rendez-vous"), mails.map { it.objet })
    }

    @Test fun `des mots seuls ramènent les mails qui en parlent, de qui que ce soit`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Devis toiture", jours = 1)
        f.recu("toits@sud.example", "Notre offre", texte = "Voici notre prix pour votre toiture.", jours = 2)
        f.envoye("contact@couverture.example", "Relance", texte = "Où en est le devis de la toiture ?", jours = 3)
        f.recu("promo@brico.example", "Promotions de janvier", texte = "Des outils en promotion.")
        val mails = f.lire { it.chercher(Liens(mots = setOf("toiture")), depuis, 20) }
        assertEquals(listOf("Devis toiture", "Notre offre", "Relance"), mails.map { it.objet })
    }

    @Test fun `avec un contact et un mot, il faut les deux`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Devis toiture", jours = 1)
        f.recu("contact@couverture.example", "Bonne année", jours = 2)
        f.recu("toits@sud.example", "Offre toiture", jours = 3)
        val mails = f.lire { it.chercher(Liens(contacts = setOf("contact@couverture.example"), mots = setOf("toiture")), depuis, 20) }
        assertEquals(listOf("Devis toiture"), mails.map { it.objet })
    }

    @Test fun `seuls les mails de la période sont cherchés, les plus récents d'abord, pas plus que demandé`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Très ancien", jours = 120)
        (1..6).forEach { f.recu("contact@couverture.example", "Mail $it", jours = it) }
        val liens = Liens(contacts = setOf("contact@couverture.example"))
        assertEquals(listOf("Mail 1", "Mail 2", "Mail 3", "Mail 4", "Mail 5", "Mail 6"), f.lire { it.chercher(liens, depuis, 20) }.map { it.objet })
        assertEquals(listOf("Mail 1", "Mail 2", "Mail 3"), f.lire { it.chercher(liens, depuis, 3) }.map { it.objet })
    }

    @Test fun `sans lien, rien n'est cherché`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Votre devis")
        assertEquals(emptyList<Mail>(), f.lire { it.chercher(Liens(), depuis, 20) })
        assertFalse(f.commandes().any { "SEARCH" in it })
    }

    @Test fun `les réponses citent le mail auquel elles répondent`() {
        val f = demarrer()
        val demande = f.envoye("contact@couverture.example", "Demande de devis", jours = 3)
        f.recu("contact@couverture.example", "Re: Demande de devis", jours = 1, reponseA = demande)
        val mails = f.lire { it.chercher(Liens(contacts = setOf("contact@couverture.example")), depuis, 20) }
        assertEquals(listOf(demande), mails[0].cites)
        assertEquals(demande, mails[1].identifiant)
    }

    @Test fun `le texte d'un mail garde ses paragraphes`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Votre devis", texte = "Bonjour,\r\n\r\nVoici le devis.\r\n\r\n\r\n\r\nCordialement,\r\nMartin")
        f.recu("toits@sud.example", "Notre offre", jours = 1, html = "<html><head><style>p{color:red}</style></head><body><p>Bonjour,</p><p>Voici notre <b>offre</b> &agrave; 1&nbsp;200&nbsp;&euro;.</p><script>alert(1)</script></body></html>")
        val mails = f.lire { boite -> boite.chercher(Liens(mots = setOf("devis", "offre")), depuis, 20).map(boite::completer) }
        assertEquals("Bonjour,\n\nVoici le devis.\n\nCordialement,\nMartin", mails[0].texte)
        assertEquals("Bonjour,\nVoici notre offre à 1 200 €.", mails[1].texte)
    }

    @Test fun `les PDF et les photos joints sont listés, puis lus à la demande`() {
        val f = demarrer()
        val devis = FauxServeurMail.pdf(5000)
        f.recu(
            "contact@couverture.example", "Votre devis",
            pieces = listOf(
                Jointe("Devis Martin Couverture.pdf", "application/pdf", devis),
                Jointe("logo.png", "image/png", ByteArray(800), joint = false),
                Jointe("chantier.jpg", "image/jpeg", ByteArray(3000)),
                Jointe("tableur.ods", "application/vnd.oasis.opendocument.spreadsheet", ByteArray(100)),
                Jointe("scan.PDF", "application/octet-stream", FauxServeurMail.pdf()),
            ),
        )
        val liens = Liens(contacts = setOf("contact@couverture.example"))
        val mail = f.lire { boite -> boite.completer(boite.chercher(liens, depuis, 20).single()) }
        assertEquals(listOf("Devis Martin Couverture.pdf", "chantier.jpg", "scan.PDF"), mail.pieces.map { it.nom })
        assertEquals(listOf("application/pdf", "image/jpeg", "application/pdf"), mail.pieces.map { it.type })
        assertEquals("Bonjour.", mail.texte)
        assertArrayEquals(devis, f.lire { it.piece(mail, mail.pieces[0], 1_000_000) })
        // Trop grosse pour la limite donnée : rien, plutôt qu'un morceau.
        assertNull(f.lire { it.piece(mail, mail.pieces[0], 1000) })
    }

    @Test fun `rien n'est marqué comme lu, déplacé ni supprimé`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Votre devis toiture", pieces = listOf(Jointe("devis.pdf", "application/pdf", FauxServeurMail.pdf())))
        f.envoye("contact@couverture.example", "Demande de devis")
        f.lire { boite ->
            val mails = boite.chercher(Liens(contacts = setOf("contact@couverture.example")), depuis, 20).map(boite::completer)
            mails.forEach { mail -> mail.pieces.forEach { boite.piece(mail, it, 1_000_000) } }
            boite.compter("toiture", depuis)
            boite.correspondants("couverture", depuis)
        }
        assertFalse(f.marques())
        assertEquals(1, f.combien("INBOX"))
        assertEquals(1, f.combien("Sent"))
        val commandes = f.commandes()
        assertTrue(commandes.toString(), commandes.none { it in setOf("SELECT", "STORE", "UID STORE", "EXPUNGE", "UID EXPUNGE", "COPY", "UID COPY", "MOVE", "UID MOVE", "APPEND", "DELETE", "CREATE", "RENAME") })
        assertTrue(commandes.toString(), "EXAMINE" in commandes)
    }

    @Test fun `les mots du titre sont comptés dans la boîte`() {
        val f = demarrer()
        f.recu("n.leroy@assur-pro.example", "Votre assurance", jours = 1)
        f.recu("sinistres@assur-pro.example", "Dossier", texte = "Votre assurance du local est à jour.", jours = 2)
        f.envoye("n.leroy@assur-pro.example", "Question sur mon assurance", jours = 3)
        f.recu("n.leroy@assur-pro.example", "Vieille assurance", jours = 200)
        assertEquals(3, f.lire { it.compter("assurance", depuis) })
        assertEquals(0, f.lire { it.compter("tracteur", depuis) })
        assertEquals(3, f.lire { it.compterDe("assur-pro.example", depuis) })
    }

    @Test fun `la boîte propose ceux dont le nom ou l'adresse contient ce qui est écrit`() {
        val f = demarrer()
        f.recu("n.leroy@assur-pro.example", "Votre contrat", jours = 1, nom = "Assur Pro · Nadia Leroy")
        f.recu("n.leroy@assur-pro.example", "Votre échéance", jours = 4, nom = "Assur Pro · Nadia Leroy")
        f.recu("sinistres@assur-pro.example", "Votre déclaration", jours = 20, nom = "Assur Pro · Service sinistres")
        f.envoye("n.leroy@assur-pro.example", "Question", jours = 2, copie = "comptable@cabinet.example")
        f.recu("promo@brico.example", "Promotions")
        val trouves = f.lire { it.correspondants("assur", depuis) }
        assertEquals(listOf("n.leroy@assur-pro.example", "sinistres@assur-pro.example"), trouves.map { it.qui.adresse })
        assertEquals(listOf(3, 1), trouves.map { it.mails })
        assertEquals("Assur Pro · Nadia Leroy", trouves[0].qui.nom)
        assertEquals(emptyList<Trouve>(), f.lire { it.correspondants("camille", depuis) })
    }

    @Test fun `une coupure en pleine lecture se dit, sans rien inventer`() {
        val f = demarrer()
        f.recu("contact@couverture.example", "Votre devis")
        f.coupure = "SEARCH"
        assertEquals(Releve.Rate(PanneMail.SERVEUR_MUET), f.connexion().ouvrir(f.compte(), null) { it.chercher(Liens(mots = setOf("devis")), depuis, 20) })
    }

    @Test fun `une recherche refusée par la boîte se dit, elle ne passe pas pour « aucun mail »`() {
        val boite = demarrer()
        boite.recu("contact@couverture.example", "Devis toiture")
        boite.refus = "toiture"
        assertEquals(Releve.Rate(PanneMail.RECHERCHE_REFUSEE), boite.connexion().ouvrir(boite.compte(), null) { it.chercher(Liens(mots = setOf("toiture")), 0, 20) })
    }

    @Test fun `la connexion n'est réussie que si la boîte accepte aussi de chercher`() {
        val boite = demarrer()
        boite.recu("contact@couverture.example", "Devis toiture")
        boite.refus = "SUBJECT"
        assertEquals(Releve.Rate(PanneMail.RECHERCHE_REFUSEE), boite.connexion().tester(boite.compte()))
    }

    @Test fun `un mail classé dans un dossier est retrouvé, avec son texte et ses pièces`() {
        val boite = demarrer()
        val devis = FauxServeurMail.pdf(3000)
        boite.recu("contact@couverture.example", "Devis toiture", "Voici.", jours = 3, dossier = "Travaux", pieces = listOf(Jointe("Devis.pdf", "application/pdf", devis)))
        boite.recu("contact@couverture.example", "Relance toiture", jours = 1)
        val mails = boite.lire { b -> b.chercher(Liens(contacts = setOf("contact@couverture.example")), 0, 20).map(b::completer) }
        assertEquals(listOf("Relance toiture", "Devis toiture"), mails.map { it.objet })
        assertEquals(listOf(null, "Travaux"), mails.map { it.dossier })
        assertEquals("Voici.", mails[1].texte?.trim())
        assertArrayEquals(devis, boite.lire { it.piece(mails[1], mails[1].pieces.single(), 10_000) })
        assertEquals(2, boite.lire { it.compter("toiture", 0) })
        assertFalse("SELECT" in boite.commandes())
    }

    @Test fun `la corbeille, les indésirables et les brouillons ne sont jamais fouillés`() {
        val boite = demarrer()
        listOf("Trash", "Corbeille", "Spam", "Courrier indésirable", "Brouillons", "Drafts").forEach { boite.recu("contact@couverture.example", "Devis toiture · $it", dossier = it) }
        boite.recu("contact@couverture.example", "Devis toiture · archivé", dossier = "Archive")
        assertEquals(listOf("Devis toiture · archivé"), boite.lire { it.chercher(Liens(mots = setOf("toiture")), 0, 20) }.map { it.objet })
        assertEquals(1, boite.lire { it.compter("toiture", 0) })
    }

    @Test fun `un mail que l'on a envoyé puis classé reste un mail envoyé`() {
        val boite = demarrer()
        boite.recu(FauxServeurMail.ADRESSE, "Ma demande", dossier = "Travaux")
        assertTrue(boite.lire { it.chercher(Liens(mots = setOf("demande")), 0, 20) }.single().envoye)
    }

    @Test fun `beaucoup de dossiers n'ouvrent pas beaucoup de connexions`() {
        val boite = demarrer()
        repeat(15) { boite.recu("contact@couverture.example", "Devis $it", dossier = "Dossier $it") }
        assertEquals(15, boite.lire { it.chercher(Liens(contacts = setOf("contact@couverture.example")), 0, 20) }.size)
        // La liaison de départ, la réception, les envoyés, et un seul dossier de plus à la fois.
        assertTrue("${boite.connexions} connexions", boite.connexions <= 4)
    }
}
