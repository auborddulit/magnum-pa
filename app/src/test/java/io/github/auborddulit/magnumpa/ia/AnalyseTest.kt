package io.github.auborddulit.magnumpa.ia

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** La réponse de l'IA est toujours revérifiée : au moindre écart, elle est jetée. Données fictives. */
@RunWith(RobolectricTestRunner::class)
class AnalyseTest {
    private fun change(json: String, changement: JSONObject.() -> Unit): String = JSONObject(json).apply(changement).toString()

    @Test fun `une réponse à la bonne forme est lue en entier`() {
        val lue = Analyse.lire(
            FauxClaude.point(
                questions = listOf(FauxClaude.question("Tu retiens quelle offre ?", "Martin 8 420 € · Toits du Sud 10 260 €", "Martin", "Toits du Sud")),
                brouillons = listOf(FauxClaude.brouillon("m2", "Contact@Couverture.example")),
                devis = listOf(FauxClaude.devis("Devis Martin.pdf", "Martin Couverture", "8 420,00 €")), comparaison = "Écart de 1 840 €.",
            ),
        )!!
        assertEquals("Deux devis reçus. Il te reste à choisir.", lue.point)
        assertEquals(listOf("Martin", "Toits du Sud"), lue.questions.single().choix)
        assertNull(lue.questions.single().reponse)
        assertEquals("contact@couverture.example", lue.brouillons.single().destinataire)
        assertEquals("m2", lue.brouillons.single().enReponseA)
        assertTrue("[À COMPLÉTER]" in lue.brouillons.single().texte)
        assertEquals("8 420,00 €", lue.devis.single().totalTtc)
        assertEquals(listOf("La dépose n'apparaît pas."), lue.devis.single().aVerifier)
        assertEquals("Écart de 1 840 €.", lue.comparaison)
    }

    @Test fun `un champ en trop, en moins ou du mauvais genre fait jeter toute la réponse`() {
        val bon = FauxClaude.point(questions = listOf(FauxClaude.question("Oui ou non ?", "", "Oui", "Non")), brouillons = listOf(FauxClaude.brouillon("", "a@b.example")))
        assertNotNull(Analyse.lire(bon))
        assertNull(Analyse.lire(change(bon) { put("action", "envoyer") }))
        assertNull(Analyse.lire(change(bon) { remove("comparaison") }))
        assertNull(Analyse.lire(change(bon) { put("semble_terminee", "oui") }))
        assertNull(Analyse.lire(change(bon) { put("point", 12) }))
        assertNull(Analyse.lire(change(bon) { put("point", "   ") }))
        assertNull(Analyse.lire(change(bon) { put("questions", "aucune") }))
        assertNull(Analyse.lire(change(bon) { getJSONArray("questions").getJSONObject(0).put("envoyer_a", "x@y.example") }))
        assertNull(Analyse.lire(change(bon) { getJSONArray("brouillons").getJSONObject(0).put("texte", "") }))
        assertNull(Analyse.lire(change(bon) { getJSONArray("brouillons").getJSONObject(0).remove("destinataire") }))
        assertNull(Analyse.lire(change(bon) { getJSONArray("questions").getJSONObject(0).getJSONArray("choix").put(3) }))
        assertNull(Analyse.lire("Voici le point : tout va bien."))
        assertNull(Analyse.lire("[]"))
        assertNull(Analyse.lire(""))
    }

    @Test fun `une réponse démesurée est jetée`() {
        assertNull(Analyse.lire(FauxClaude.point(point = "x".repeat(1501))))
        assertNull(Analyse.lire(FauxClaude.point(questions = List(7) { FauxClaude.question("Question $it ?") })))
        assertNull(Analyse.lire(FauxClaude.point(brouillons = List(7) { FauxClaude.brouillon("", "a@b.example") })))
        assertNull(Analyse.lire(FauxClaude.point(brouillons = listOf(FauxClaude.brouillon("", "a@b.example", texte = "x".repeat(8001))))))
    }

    @Test fun `des choix hors gabarit sont retirés, et la question garde son champ libre`() {
        fun choix(vararg c: String) = Analyse.lire(FauxClaude.point(questions = listOf(FauxClaude.question("Quand ?", "", *c))))!!.questions.single().choix
        assertEquals(listOf("Lundi", "Mardi"), choix("Lundi", " Mardi "))
        assertEquals(listOf("1", "2", "3", "4"), choix("1", "2", "3", "4"))
        assertEquals(emptyList<String>(), choix("1", "2", "3", "4", "5"))
        assertEquals(emptyList<String>(), choix("Une seule"))
        assertEquals(emptyList<String>(), choix("Oui", "x".repeat(31)))
        assertEquals(emptyList<String>(), choix("Oui", "oui"))
        assertEquals(emptyList<String>(), choix("Oui", ""))
        assertEquals(emptyList<String>(), choix())
    }

    @Test fun `les caractères de commande sont retirés et le point tient sur des lignes propres`() {
        val lue = Analyse.lire(FauxClaude.point(point = "Tout\u0000 va\n bien.\u0007", brouillons = listOf(FauxClaude.brouillon("", "a@b.example", texte = "Bonjour,\r\n\r\nMerci.\u0000"))))!!
        assertEquals("Tout va bien.", lue.point)
        assertEquals("Bonjour,\n\nMerci.", lue.brouillons.single().texte)
    }

    @Test fun `deux questions de même texte gardent chacune leur repère`() {
        val lue = Analyse.lire(FauxClaude.point(questions = listOf(FauxClaude.question("Oui ?"), FauxClaude.question("Oui ?"))))!!
        assertEquals(2, lue.questions.map { it.id }.distinct().size)
    }

    @Test fun `une retouche ne rend qu'un objet et un texte`() {
        assertEquals("Re: Bilan" to "Bonjour,\n\nMerci.", Analyse.lireRetouche("""{"objet":"Re: Bilan","texte":"Bonjour,\n\nMerci."}"""))
        assertNull(Analyse.lireRetouche("""{"objet":"Re: Bilan","texte":"Bonjour.","destinataire":"x@y.example"}"""))
        assertNull(Analyse.lireRetouche("""{"objet":"Re: Bilan","texte":""}"""))
        assertNull(Analyse.lireRetouche("""{"texte":"Bonjour."}"""))
    }

    @Test fun `la forme imposée à l'API interdit tout champ en plus`() {
        fun objets(o: JSONObject): List<JSONObject> = listOf(o) + o.optJSONObject("properties")?.let { p -> p.keys().asSequence().flatMap { objets(p.getJSONObject(it)) }.toList() }.orEmpty() +
            o.optJSONObject("items")?.let(::objets).orEmpty()
        val tous = objets(Consignes.schema()).filter { it.getString("type") == "object" }
        assertEquals(5, tous.size)
        tous.forEach { o ->
            assertEquals(false, o.getBoolean("additionalProperties"))
            assertEquals(o.getJSONObject("properties").keys().asSequence().toSet(), List(o.getJSONArray("required").length()) { o.getJSONArray("required").getString(it) }.toSet())
        }
    }

    @Test fun `un point gardé sur le téléphone se relit tel quel`() {
        val avis = Avis(
            quand = 1_800_000_000_000, point = "Deux devis reçus.", prochaine = "Choisir.", terminee = false,
            questions = listOf(Question("q1", "Quelle offre ?", "A ou B", listOf("A", "B"), "B"), Question("q2", "Quand ?", "", emptyList())),
            brouillons = listOf(Brouillon("b1", "cle-du-mail", "a@b.example", "Re: Devis", "Bonjour,\n[À COMPLÉTER]", regle = true)),
            devis = listOf(Devis("Devis.pdf", "Martin", "7 janv.", "31 janv.", "1", "2", "3", "Acompte", listOf("Dépose"))), comparaison = "Écart.",
            lectures = listOf(Lecture("f:Devis.pdf", "Devis.pdf", 2), Lecture("p:abc:2", "Contrat.pdf", 90, PasLu.TROP_DE_PAGES)),
        )
        assertEquals(avis, Avis.depuisJson(JSONObject(avis.versJson().toString())))
        assertEquals(1, avis.brouillons.single().manques)
        assertEquals(listOf("q2"), avis.ouvertes.map { it.id })
        assertTrue(avis.avecReponse("q2", "Lundi").toutRepondu)
    }
}
