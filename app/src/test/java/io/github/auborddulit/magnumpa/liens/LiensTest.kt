package io.github.auborddulit.magnumpa.liens

import io.github.auborddulit.magnumpa.mail.Correspondant
import io.github.auborddulit.magnumpa.mail.Mail
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Les règles qui relient des mails à une tâche. Toutes les données sont fictives. */
@RunWith(RobolectricTestRunner::class)
class LiensTest {
    private var numero = 0L

    private fun mail(de: String, objet: String = "Devis", date: Long = 0, id: String = "", cites: List<String> = emptyList(), envoye: Boolean = false, pour: List<String> = listOf("camille@exemple.fr")) =
        Mail(envoye, ++numero, 1, id, cites, Correspondant(de.substringBefore('@'), de), pour.map { Correspondant(it, it) }, objet, date)

    @Test fun `ce qui est écrit devient un contact, une entreprise ou un mot`() {
        assertEquals(Lien.Contact("paul@couverture.example"), Lien.lire(" Paul@Couverture.example "))
        assertEquals(Lien.Domaine("couverture.example"), Lien.lire("@couverture.example"))
        assertEquals(Lien.Domaine("couverture.example"), Lien.lire("Couverture.example"))
        assertEquals(Lien.Mot("devis toiture"), Lien.lire("Devis  toiture"))
        assertNull(Lien.lire("  "))
        assertNull(Lien.lire("ab"))
    }

    @Test fun `un domaine partagé par tout le monde n'est jamais un lien`() {
        assertNull(Lien.lire("gmail.com"))
        assertNull(Lien.lire("@orange.fr"))
        assertEquals(Lien.Contact("paul@gmail.com"), Lien.lire("paul@gmail.com"))
    }

    @Test fun `les liens s'ajoutent, se retirent et se gardent`() {
        val liens = Liens() + Lien.Contact("paul@couverture.example") + Lien.Domaine("assur-pro.example") + Lien.Mot("toiture")
        assertFalse(liens.vide)
        assertTrue(liens.aQuelquUn)
        assertEquals(listOf("paul@couverture.example", "assur-pro.example", "toiture"), liens.tous.map { it.texte })
        assertEquals(liens, Liens.depuisJson(JSONObject(liens.versJson().toString())))
        val restants = liens - Lien.Contact("paul@couverture.example") - Lien.Domaine("assur-pro.example")
        assertFalse(restants.aQuelquUn)
        assertTrue((restants - Lien.Mot("toiture")).vide)
        assertTrue(Liens.depuisJson(null).vide)
    }

    @Test fun `un mail concerne la tâche s'il vient d'un contact ou d'une entreprise rattachés, ou s'il leur est envoyé`() {
        val liens = Liens(contacts = setOf("paul@couverture.example"), domaines = setOf("assur-pro.example"))
        assertTrue(liens.concerne(mail("Paul@Couverture.example")))
        assertTrue(liens.concerne(mail("n.leroy@assur-pro.example")))
        assertTrue(liens.concerne(mail("n.leroy@agence.assur-pro.example")))
        assertFalse(liens.concerne(mail("jean@couverture.example")))
        assertFalse(liens.concerne(mail("x@pasassur-pro.example")))
        assertTrue(liens.concerne(mail("camille@exemple.fr", envoye = true, pour = listOf("ami@ailleurs.example", "paul@couverture.example"))))
        // Un mail reçu où le contact n'est qu'en copie ne vient pas de lui.
        assertFalse(liens.concerne(mail("jean@ailleurs.example", pour = listOf("paul@couverture.example"))))
    }

    @Test fun `les mails qui se répondent forment une conversation, la plus récente d'abord`() {
        val demande = mail("camille@exemple.fr", "Demande de devis", 10, "<a>", envoye = true, pour = listOf("paul@couverture.example"))
        val reponse = mail("paul@couverture.example", "Re: Demande de devis", 20, "<b>", listOf("<a>"))
        val relance = mail("camille@exemple.fr", "RE: Re: Demande de devis", 30, "<c>", listOf("<a>", "<b>"), envoye = true)
        val autre = mail("toits@sud.example", "Notre offre", 25, "<d>")
        val sansId = mail("promo@brico.example", "Promotions", 5)
        val conversations = Regles.conversations(listOf(autre, relance, sansId, demande, reponse))
        assertEquals(listOf(listOf("<a>", "<b>", "<c>"), listOf("<d>"), listOf("")), conversations.map { c -> c.mails.map { it.identifiant } })
        assertEquals("Demande de devis", conversations[0].objet)
        assertEquals(relance, conversations[0].dernier)
        assertEquals(demande.cle, conversations[0].cle)
        assertEquals(setOf("<a>", "<b>", "<c>"), conversations[0].identifiants)
    }

    @Test fun `une réponse dont l'original manque rejoint quand même sa conversation`() {
        val reponse = mail("paul@couverture.example", "Re: Devis", 20, "<b>", listOf("<a>"))
        val suite = mail("paul@couverture.example", "Re: Devis", 30, "<c>", listOf("<a>"))
        assertEquals(1, Regles.conversations(listOf(reponse, suite)).size)
    }

    @Test fun `une conversation écartée emporte ses réponses futures`() {
        val ecartes = setOf("<a>", "<b>")
        assertTrue(Regles.ecarte(mail("x@y.example", id = "<a>"), ecartes))
        assertTrue(Regles.ecarte(mail("x@y.example", id = "<z>", cites = listOf("<b>")), ecartes))
        assertFalse(Regles.ecarte(mail("x@y.example", id = "<z>", cites = listOf("<q>")), ecartes))
        assertFalse(Regles.ecarte(mail("x@y.example", id = "<a>"), emptySet()))
        // Un mail sans identifiant s'écarte par sa clé.
        val sansId = mail("x@y.example")
        assertTrue(Regles.ecarte(sansId, setOf(sansId.cle)))
    }

    @Test fun `ceux qui ont écrit sans être rattachés sont proposés, sauf l'utilisateur`() {
        val mails = listOf(
            mail("paul@couverture.example", date = 30),
            mail("paul@couverture.example", date = 10),
            mail("toits@sud.example", date = 20),
            mail("camille@exemple.fr", date = 40, envoye = true, pour = listOf("toits@sud.example", "Camille@exemple.fr", "n.leroy@assur-pro.example")),
            mail("deja@rattache.example", date = 50),
        )
        val trouves = Regles.aRattacher(mails, Liens(contacts = setOf("deja@rattache.example"), domaines = setOf("assur-pro.example")), "camille@exemple.fr")
        assertEquals(listOf("toits@sud.example" to 2, "paul@couverture.example" to 2), trouves.map { it.qui.adresse to it.mails })
        assertEquals(listOf(40L, 30L), trouves.map { it.dernier })
    }

    @Test fun `les mots du titre à chercher sont les plus parlants`() {
        assertEquals(listOf("assurance", "local"), Regles.motsDuTitre("Assurance du local"))
        assertEquals(listOf("logiciel", "caisse"), Regles.motsDuTitre("Changer le logiciel de caisse"))
        assertEquals(listOf("comptable", "facture"), Regles.motsDuTitre("Envoyer la facture 2026 au comptable"))
        assertEquals(emptyList<String>(), Regles.motsDuTitre("Payer le mois de février"))
        assertEquals(listOf("réfection", "toiture", "atelier"), Regles.motsDuTitre("Devis réfection toiture de l'atelier"))
    }

    @Test fun `l'objet d'une conversation perd ses Re accumulés`() {
        assertEquals("Demande de devis", Conversation.sansReponse("RE: Re : TR: Demande de devis"))
        assertEquals("Réunion", Conversation.sansReponse("Réunion"))
    }
}
