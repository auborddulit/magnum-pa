package io.github.auborddulit.magnumpa

import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.mail.CompteMail
import io.github.auborddulit.magnumpa.mail.FauxServeurMail
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Securite
import io.github.auborddulit.magnumpa.taches.Envoyes
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** L'écran « Boîte mail », face à une fausse boîte. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@ConscryptMode(ConscryptMode.Mode.OFF)
class BoiteViewModelTest {
    private val boite = FauxServeurMail()
    private val base = Essais.base()
    private val coffre = Essais.coffre()
    private val suivis = Essais.suivis(base, coffre)
    private var changements = 0
    private fun modele() = BoiteViewModel(Essais.app, coffre, { suivis }, boite.connexion()::tester, Dispatchers.Unconfined).apply { surChangement = { changements++ } }

    @After fun arreter() { boite.close(); base.close() }

    private fun BoiteViewModel.remplir(motDePasse: String = FauxServeurMail.MOT_DE_PASSE) {
        modifier(formulaire.copy(adresse = FauxServeurMail.ADRESSE, motDePasse = motDePasse))
        modifier(formulaire.copy(serveur = "localhost"))
        modifier(formulaire.copy(port = boite.port.toString()))
    }

    @Test fun `le serveur suit l'adresse, jusqu'à ce qu'il soit corrigé à la main`() {
        val m = modele()
        m.modifier(m.formulaire.copy(adresse = "camille@exemple.fr"))
        assertEquals("imap.exemple.fr", m.formulaire.serveur)
        m.modifier(m.formulaire.copy(adresse = "camille@atelier.example"))
        assertEquals("imap.atelier.example", m.formulaire.serveur)
        m.modifier(m.formulaire.copy(serveur = "mail.atelier.example"))
        m.modifier(m.formulaire.copy(adresse = "camille@exemple.fr"))
        assertEquals("mail.atelier.example", m.formulaire.serveur)
        // Le champ vidé, le serveur suit de nouveau l'adresse.
        m.modifier(m.formulaire.copy(serveur = ""))
        m.modifier(m.formulaire.copy(adresse = "camille@atelier.example"))
        assertEquals("imap.atelier.example", m.formulaire.serveur)
    }

    @Test fun `le port suit la sécurité, sauf s'il a été choisi à la main`() {
        val m = modele()
        m.choisirSecurite(Securite.STARTTLS)
        assertEquals("143", m.formulaire.port)
        m.choisirSecurite(Securite.TLS)
        assertEquals("993", m.formulaire.port)
        m.modifier(m.formulaire.copy(port = "1993"))
        m.choisirSecurite(Securite.STARTTLS)
        assertEquals("1993", m.formulaire.port)
    }

    @Test fun `un champ qui manque est dit avant toute connexion`() {
        val m = modele()
        fun souci() = (m.souci as SouciBoite.Saisie).champ
        m.enregistrerEtTester()
        assertEquals(SouciBoite.Champ.ADRESSE, souci())
        m.modifier(m.formulaire.copy(adresse = "camille@exemple.fr"))
        assertNull(m.souci)
        m.enregistrerEtTester()
        assertEquals(SouciBoite.Champ.MOT_DE_PASSE, souci())
        m.modifier(m.formulaire.copy(motDePasse = "inventé", serveur = "pas un serveur"))
        m.enregistrerEtTester()
        assertEquals(SouciBoite.Champ.SERVEUR, souci())
        m.modifier(m.formulaire.copy(serveur = "localhost", port = "0"))
        m.enregistrerEtTester()
        assertEquals(SouciBoite.Champ.PORT, souci())
        assertTrue(boite.demandes.isEmpty())
        assertNull(coffre.empreinte(CoffreFort.BOITE))
    }

    @Test fun `une boîte qui répond est enregistrée chiffrée, avec son dossier des envoyés`() {
        boite.envoye("contact@couverture.example", "Demande de devis")
        val m = modele().apply { remplir() }
        m.enregistrerEtTester()
        assertNull(m.souci)
        assertTrue(m.reussite)
        assertEquals(FauxServeurMail.ADRESSE, m.adresse)
        assertEquals("localhost", m.serveur)
        assertEquals(Envoyes(trouve = "Sent"), m.envoyes)
        assertEquals(boite.compte(), CompteMail.depuisTexte(coffre.lire(CoffreFort.BOITE)!!))
        assertEquals(1, changements)
        // Le mot de passe ne reste pas dans les champs, et n'est pas lisible dans ce que le téléphone garde.
        assertEquals(FormulaireBoite(), m.formulaire)
        val garde = Essais.app.getSharedPreferences("coffre", 0).all.values.joinToString()
        assertFalse(FauxServeurMail.MOT_DE_PASSE in garde)
        // Un nouveau lancement retrouve la boîte, sans rien redemander.
        val autre = modele()
        assertEquals(FauxServeurMail.ADRESSE, autre.adresse)
        assertEquals("Sent", autre.envoyes.nom)
        assertFalse(boite.marques())
    }

    @Test fun `un mauvais mot de passe est dit, et rien n'est enregistré`() {
        val m = modele().apply { remplir(motDePasse = "mauvais") }
        m.enregistrerEtTester()
        assertEquals(SouciBoite.Serveur(PanneMail.IDENTIFIANTS_REFUSES), m.souci)
        assertNull(m.adresse)
        assertNull(coffre.empreinte(CoffreFort.BOITE))
        assertEquals(0, changements)
        // Ce qui est écrit reste dans les champs, pour corriger.
        assertEquals(FauxServeurMail.ADRESSE, m.formulaire.adresse)
    }

    @Test fun `Tester la connexion relit les dossiers, et dit quand le mot de passe ne marche plus`() {
        boite.dossier("Factures")
        boite.dossier("Sent")
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        val m = modele()
        assertNull(m.dossiers)
        m.tester()
        assertTrue(m.testReussi)
        assertEquals(setOf("Factures", "Sent"), m.dossiers!!.toSet())
        assertEquals("Sent", m.envoyes.nom)
        m.testDit()

        coffre.ecrire(CoffreFort.BOITE, boite.compte(motDePasse = "changé").versTexte())
        val apres = modele()
        apres.tester()
        assertEquals(SouciBoite.Serveur(PanneMail.IDENTIFIANTS_REFUSES), apres.souci)
        assertFalse(apres.testReussi)
        // La boîte reste enregistrée tant que l'utilisateur ne l'oublie pas.
        assertEquals(FauxServeurMail.ADRESSE, apres.adresse)
    }

    @Test fun `le dossier des envoyés se montre à la main, et ce choix est gardé`() {
        boite.dossier("Sent")
        boite.dossier("Mes envois")
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        val m = modele()
        // Lire les dossiers pour choisir ne s'annonce pas comme un test réussi.
        m.chercherLesDossiers()
        assertFalse(m.testReussi)
        assertTrue("Mes envois" in m.dossiers!!)
        m.choisirEnvoyes("Mes envois")
        assertEquals(Envoyes(choisi = "Mes envois", trouve = "Sent"), m.envoyes)
        assertEquals(1, changements)
        assertEquals("Mes envois", modele().envoyes.nom)
        // Le même choix une seconde fois ne relance rien.
        m.choisirEnvoyes("Mes envois")
        assertEquals(1, changements)
    }

    @Test fun `oublier la boîte efface son mot de passe et ses mails, et garde les liens`() {
        coffre.ecrire(CoffreFort.BOITE, boite.compte().versTexte())
        coffre.ecrire(CoffreFort.ENVOYES, Envoyes(trouve = "Sent").versTexte())
        suivis.changer("t1") { it.copy(liens = Liens(mots = setOf("toiture")), mails = listOf("c1"), cherche = 5) }
        val m = modele()
        m.oublier()
        assertNull(m.adresse)
        assertNull(coffre.empreinte(CoffreFort.BOITE))
        assertNull(coffre.empreinte(CoffreFort.ENVOYES))
        assertEquals(Liens(mots = setOf("toiture")), suivis.lire("t1").liens)
        assertEquals(emptyList<String>(), suivis.lire("t1").mails)
        assertEquals(1, changements)
        // Oublier n'a rien demandé à la boîte : l'app n'y touche pas.
        assertTrue(boite.demandes.isEmpty())
    }

    @Test fun `ce que l'app voit dans la boîte est gardé, rafraîchi au bout d'un quart d'heure, et oublié avec elle`() {
        boite.recu("contact@couverture.example", "Devis", jours = 2)
        boite.recu("contact@couverture.example", "Vieux devis", jours = 20, dossier = "Archives")
        val m = modele().apply { remplir() }
        m.enregistrerEtTester()
        val vue = m.vue!!
        assertEquals(2, vue.mails)
        assertTrue(vue.dossiers.containsAll(listOf("INBOX", "Archives")))
        assertTrue(vue.dernier > 0)
        // Revenir sur l'écran aussitôt ne relance rien ; un autre écran retrouve ce qui a été vu.
        boite.demandes.clear()
        m.regarder()
        assertEquals(0, boite.demandes.size)
        assertEquals(vue, modele().apply { regarder() }.vue)
        m.oublier()
        assertNull(m.vue)
        assertNull(coffre.empreinte(CoffreFort.VUE))
    }
}
