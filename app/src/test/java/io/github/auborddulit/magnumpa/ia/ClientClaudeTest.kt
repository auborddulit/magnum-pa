package io.github.auborddulit.magnumpa.ia

import mockwebserver3.MockResponse
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.ConscryptMode

/** L'appel à l'API Claude, face à un faux service. Aucune vraie clé, aucune vraie donnée. */
@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class ClientClaudeTest {
    private val faux = FauxClaude()
    private val claude = faux.claude()
    private val contenu = JSONArray().put(JSONObject().put("type", "text").put("text", "Données inventées."))

    @After fun arreter() = faux.close()

    private fun demander(cle: String = FauxClaude.CLE) = claude.demander(cle, "claude-sonnet-5-6", "Consignes.", contenu, Consignes.schema())
    private fun panne(reponse: MockResponse): PanneIa? { faux.file += reponse; return (demander() as? ReponseIa.Echec)?.panne }

    @Test fun `la demande a la forme que l'API attend, sans outil ni historique`() {
        assertEquals(ReponseIa.Texte(FauxClaude.point()), demander())
        assertEquals(listOf("POST /v1/messages"), faux.chemins)
        val entetes = faux.enTetes.single()
        assertEquals(FauxClaude.CLE, entetes["x-api-key"])
        assertEquals("2026-10-21", entetes["anthropic-version"])
        assertTrue(entetes["content-type"]!!.startsWith("application/json"))
        val corps = faux.demandes.single()
        assertEquals(setOf("model", "max_tokens", "system", "messages", "output_config"), corps.keys().asSequence().toSet())
        assertEquals("claude-sonnet-5-6", corps.getString("model"))
        assertEquals("Consignes.", corps.getString("system"))
        // Un seul message, de l'utilisateur : pas d'historique, et aucun outil.
        assertEquals(1, corps.getJSONArray("messages").length())
        assertEquals("user", corps.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertFalse(corps.has("tools"))
        val sortie = corps.getJSONObject("output_config")
        assertEquals("medium", sortie.getString("effort"))
        assertEquals("json_schema", sortie.getJSONObject("format").getString("type"))
        assertEquals(Consignes.schema().toString(), sortie.getJSONObject("format").getJSONObject("schema").toString())
    }

    @Test fun `le test de la clé ne coûte rien et n'envoie aucune donnée`() {
        assertNull(claude.tester(FauxClaude.CLE))
        assertEquals(listOf("GET /v1/models"), faux.chemins)
        assertEquals(0, faux.demandes.size)
        assertEquals(PanneIa.CLE_REFUSEE, claude.tester("sk-ant-une-autre-cle-inventee"))
    }

    @Test fun `chaque refus de l'API devient une panne qui dit quoi faire`() {
        assertEquals(PanneIa.CLE_REFUSEE, (demander("sk-ant-mauvaise-cle-inventee") as ReponseIa.Echec).panne)
        assertEquals(PanneIa.CLE_REFUSEE, panne(FauxClaude.erreur(403, "permission_error", "refusé")))
        assertEquals(PanneIa.CREDIT_EPUISE, panne(FauxClaude.erreur(402, "billing_error", "crédit épuisé")))
        assertEquals(PanneIa.CREDIT_EPUISE, panne(FauxClaude.erreur(400, "billing_error", "crédit épuisé")))
        assertEquals(PanneIa.MODELE_INDISPONIBLE, panne(FauxClaude.erreur(404, "not_found_error", "modèle inconnu")))
        assertEquals(PanneIa.TROP_GROS, panne(FauxClaude.erreur(413, "request_too_large", "trop gros")))
        assertEquals(PanneIa.DEBORDEE, panne(FauxClaude.erreur(429, "rate_limit_error", "trop de demandes")))
        assertEquals(PanneIa.PLAFOND_CLAUDE, panne(FauxClaude.erreur(429, "rate_limit_error", "plafond", JSONObject().put("error_code", "enforced_spend_limit_reached"))))
        assertEquals(PanneIa.DEBORDEE, panne(FauxClaude.erreur(529, "overloaded_error", "débordé")))
        assertEquals(PanneIa.DEBORDEE, panne(FauxClaude.erreur(500, "api_error", "panne")))
        // Une demande que Claude ne veut pas traiter (un PDF abîmé, par exemple) : cette tâche-là est refusée.
        assertEquals(PanneIa.DEMANDE_REFUSEE, panne(FauxClaude.erreur(400, "invalid_request_error", "demande mal formée")))
    }

    @Test fun `une réponse coupée, refusée ou hors gabarit n'est jamais utilisée`() {
        assertEquals(PanneIa.DEMANDE_REFUSEE, panne(FauxClaude.message(FauxClaude.point(), "refusal")))
        assertEquals(PanneIa.REPONSE_INVALIDE, panne(FauxClaude.message(FauxClaude.point().dropLast(20), "max_tokens")))
        assertEquals(PanneIa.REPONSE_INVALIDE, panne(FauxClaude.message(FauxClaude.point(), "schema_enforcement_failed")))
        assertEquals(PanneIa.REPONSE_INVALIDE, panne(FauxClaude.message(FauxClaude.point(), "tool_use")))
        assertEquals(PanneIa.REPONSE_INVALIDE, panne(MockResponse.Builder().code(200).body("<html>Portail de l'hôtel</html>").build()))
        assertEquals(PanneIa.REPONSE_INVALIDE, panne(MockResponse.Builder().code(200).body("""{"type":"message","stop_reason":"end_turn","content":[]}""").build()))
        assertEquals(PanneIa.REPONSE_INVALIDE, panne(MockResponse.Builder().code(200).body("x".repeat(3_000_000)).build()))
    }

    @Test fun `la clé ne suit pas une redirection et ne part jamais ailleurs`() {
        val ailleurs = FauxClaude()
        try {
            faux.file += MockResponse.Builder().code(307).addHeader("Location", ailleurs.serveur.url("/v1/messages").toString()).build()
            assertTrue(demander() is ReponseIa.Echec)
            assertEquals(0, ailleurs.chemins.size)
        } finally {
            ailleurs.close()
        }
        // Une adresse de service qui ne serait pas chiffrée est refusée avant tout envoi.
        val enClair = ClientClaude(faux.client(), "http://localhost:${faux.serveur.port}/".toHttpUrl())
        assertEquals(PanneIa.SANS_RESEAU, (enClair.demander(FauxClaude.CLE, "claude-sonnet-5-6", "Consignes.", contenu, Consignes.schema()) as ReponseIa.Echec).panne)
        assertEquals(1, faux.chemins.size)
    }

    @Test fun `une clé qui contient autre chose qu'une clé est refusée avant tout envoi`() {
        listOf("", "   ", "sk-ant-inventee\nx-autre: 1", "clé avec des espaces", "sk-ant-é").forEach { cle ->
            assertEquals(PanneIa.CLE_REFUSEE, (demander(cle) as ReponseIa.Echec).panne)
            assertEquals(PanneIa.CLE_REFUSEE, claude.tester(cle))
        }
        assertEquals(0, faux.chemins.size)
    }

    @Test fun `sans réseau, la panne le dit`() {
        faux.close()
        assertEquals(PanneIa.SANS_RESEAU, (demander() as ReponseIa.Echec).panne)
        assertEquals(PanneIa.SANS_RESEAU, claude.tester(FauxClaude.CLE))
    }

    @Test fun `le service de confiance par défaut est celui d'Anthropic, en https`() {
        assertEquals("https://api.anthropic.com/", ClientClaude.SERVICE.toString())
    }
}
