package io.github.auborddulit.magnumpa.ia

import io.github.auborddulit.magnumpa.nextcloud.Dav
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Pourquoi l'IA n'a rien donné. Rien n'est alors écrit, et la tâche garde son dernier état connu (règle 10). */
enum class PanneIa {
    CLE_REFUSEE, CREDIT_EPUISE,
    /** Le plafond de dépense du mois, réglé chez Anthropic, est atteint. */
    PLAFOND_CLAUDE,
    MODELE_INDISPONIBLE,
    /** Claude est débordé ou en panne : à réessayer plus tard. */
    DEBORDEE,
    SANS_RESEAU,
    /** Claude a refusé de traiter cette tâche. */
    DEMANDE_REFUSEE,
    /** La tâche, ses mails et ses fichiers pèsent plus que ce que Claude accepte. */
    TROP_GROS,
    /** La limite d'appels du jour, réglée dans l'app, est atteinte. */
    LIMITE_DU_JOUR,
    /** La réponse n'a pas la forme attendue : elle est jetée. */
    REPONSE_INVALIDE,
    /** Le téléphone n'a pas pu garder le point. */
    STOCKAGE,
    /** La limite de recherches sur le Web du jour, réglée dans l'app, est atteinte. */
    LIMITE_DES_RECHERCHES,
    /** La recherche sur le Web n'est pas permise sur le compte Anthropic de l'utilisateur. */
    RECHERCHE_COUPEE,
}

/** Ce que Claude a répondu : un texte JSON à revérifier, ou une panne. */
sealed interface ReponseIa {
    data class Texte(val json: String) : ReponseIa { override fun toString() = "Texte(…)" }
    data class Echec(val panne: PanneIa) : ReponseIa
}

/** Ce qu'une recherche sur le Web a rendu : un texte JSON à revérifier et les pages que le moteur a montrées, ou une panne. */
sealed interface ReponseWeb {
    class Trouve(val json: String, val pages: Set<String>) : ReponseWeb { override fun toString() = "Trouve(…)" }
    /** [repondu] : faux quand Claude n'a rien fait, et donc rien facturé. */
    data class Echec(val panne: PanneIa, val repondu: Boolean = false) : ReponseWeb
}

/**
 * L'appel à l'API Claude, en HTTPS direct. Repris de John McClean.
 * - La clé ne part que vers Anthropic : aucune redirection n'est suivie.
 * - L'analyse : un appel, une réponse, ni historique, ni outil (règle 6). La forme de la réponse est
 *   imposée par l'API, puis toujours revérifiée par l'app ([Analyse.lire]).
 * - La recherche sur le Web ([chercher]) est un appel à part, avec ce seul outil.
 * - Rien de ce qui est envoyé ou reçu n'est écrit dans un journal.
 */
class ClientClaude(private val client: OkHttpClient = clientPatient(), private val service: HttpUrl = SERVICE.toHttpUrl()) {

    /** Essaie la clé sans rien dépenser ni rien envoyer de l'utilisateur : la liste des modèles suffit. Null si elle marche. */
    fun tester(cle: String): PanneIa? {
        if (!ecrivable(cle)) return PanneIa.CLE_REFUSEE
        val demande = preparer(cle, "v1/models?limit=1")?.get()?.build() ?: return PanneIa.SANS_RESEAU
        return try {
            client.newCall(demande).execute().use { reponse -> if (reponse.code == 200) null else panne(reponse.code, corps(reponse)) }
        } catch (_: IOException) {
            PanneIa.SANS_RESEAU
        }
    }

    /**
     * Demande une réponse au [modele]. [systeme] porte les consignes ; [contenu] porte les données
     * (textes, PDF, photos) ; [schema] est la forme JSON imposée.
     */
    fun demander(cle: String, modele: String, systeme: String, contenu: JSONArray, schema: JSONObject): ReponseIa {
        val corps = JSONObject()
            .put("model", modele)
            .put("max_tokens", SORTIE_MAX)
            .put("system", systeme)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", contenu)))
            .put("output_config", JSONObject().put("effort", "medium").put("format", JSONObject().put("type", "json_schema").put("schema", schema)))
            .toString()
        if (!ecrivable(cle)) return ReponseIa.Echec(PanneIa.CLE_REFUSEE)
        val demande = preparer(cle, "v1/messages")?.post(corps.toRequestBody(JSON))?.build() ?: return ReponseIa.Echec(PanneIa.SANS_RESEAU)
        return try {
            client.newCall(demande).execute().use { reponse ->
                val lu = corps(reponse)
                if (reponse.code == 200) lire(lu) else ReponseIa.Echec(panne(reponse.code, lu))
            }
        } catch (_: IOException) {
            ReponseIa.Echec(PanneIa.SANS_RESEAU)
        }
    }

    /**
     * Cherche sur le Web, avec l'outil de recherche de l'API et lui seul, [recherches] fois au plus.
     * [message] est tout ce qui part : cet appel ne reçoit jamais de mail, de note ni de fichier.
     * Les recherches se font chez Anthropic ; l'app, elle, ne visite aucune page.
     */
    fun chercher(cle: String, modele: String, systeme: String, message: String, schema: JSONObject, recherches: Int): ReponseWeb {
        if (!ecrivable(cle)) return ReponseWeb.Echec(PanneIa.CLE_REFUSEE)
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", message))
        val pages = linkedSetOf<String>()
        var restantes = recherches
        var repondu = false
        repeat(TOURS) {
            val corps = JSONObject()
                .put("model", modele).put("max_tokens", SORTIE_MAX).put("system", systeme).put("messages", messages)
                .put("tools", JSONArray().put(JSONObject().put("type", OUTIL_WEB).put("name", "web_search").put("max_uses", restantes)))
                .put("output_config", JSONObject().put("effort", "medium").put("format", JSONObject().put("type", "json_schema").put("schema", schema)))
                .toString()
            val demande = preparer(cle, "v1/messages")?.post(corps.toRequestBody(JSON))?.build() ?: return ReponseWeb.Echec(PanneIa.SANS_RESEAU, repondu)
            val (code, lu) = try {
                client.newCall(demande).execute().use { it.code to corps(it) }
            } catch (_: IOException) {
                return ReponseWeb.Echec(PanneIa.SANS_RESEAU, repondu)
            }
            if (code != 200) return ReponseWeb.Echec(if (code == 400 && coupee(lu)) PanneIa.RECHERCHE_COUPEE else panne(code, lu), repondu)
            repondu = true
            try {
                val o = JSONObject(lu)
                val blocs = o.getJSONArray("content")
                val liste = (0 until blocs.length()).map { blocs.getJSONObject(it) }
                // Les pages rendues par le moteur : seules elles pourront servir de source.
                liste.filter { it.optString("type") == "web_search_tool_result" }.forEach { bloc ->
                    bloc.optJSONArray("content")?.let { r -> (0 until r.length()).forEach { i -> r.optJSONObject(i)?.optString("url")?.takeIf(String::isNotEmpty)?.let(pages::add) } }
                }
                when (o.optString("stop_reason")) {
                    "end_turn" -> return liste.lastOrNull { it.optString("type") == "text" }?.getString("text")?.let { ReponseWeb.Trouve(it, pages) }
                        ?: ReponseWeb.Echec(PanneIa.REPONSE_INVALIDE, true)
                    "refusal" -> return ReponseWeb.Echec(PanneIa.DEMANDE_REFUSEE, true)
                    // Claude s'est arrêté au milieu de ses recherches : on lui rend sa réponse telle quelle pour qu'il finisse,
                    // sans jamais dépasser le nombre de recherches permis.
                    "pause_turn" -> {
                        restantes -= o.optJSONObject("usage")?.optJSONObject("server_tool_use")?.optInt("web_search_requests") ?: 0
                        if (restantes <= 0) return ReponseWeb.Echec(PanneIa.REPONSE_INVALIDE, true)
                        messages.put(JSONObject().put("role", "assistant").put("content", blocs))
                    }
                    else -> return ReponseWeb.Echec(PanneIa.REPONSE_INVALIDE, true)
                }
            } catch (_: JSONException) {
                return ReponseWeb.Echec(PanneIa.REPONSE_INVALIDE, true)
            }
        }
        return ReponseWeb.Echec(PanneIa.REPONSE_INVALIDE, true)
    }

    /** Vrai si le refus vient de la recherche sur le Web elle-même : elle se règle sur le compte Anthropic. */
    private fun coupee(corps: String): Boolean = try {
        JSONObject(corps).optJSONObject("error")?.optString("message").orEmpty().lowercase().let { "web search" in it || "web_search" in it }
    } catch (_: JSONException) {
        false
    }

    /** Faux si la clé ne peut pas être mise dans un en-tête : elle n'est alors envoyée nulle part. */
    private fun ecrivable(cle: String): Boolean = cle.isNotEmpty() && cle.none { it <= ' ' || it > '~' }

    /** Null si l'adresse du service n'est pas sûre : rien ne part. */
    private fun preparer(cle: String, chemin: String): Request.Builder? {
        // La clé ne doit jamais partir ailleurs que vers le service, ni sans chiffrement.
        val adresse = service.resolve(chemin)?.takeIf { it.isHttps && it.host == service.host } ?: return null
        return Request.Builder().url(adresse).header("x-api-key", cle).header("anthropic-version", VERSION).header("User-Agent", "MagnumPA")
    }

    private fun corps(reponse: okhttp3.Response): String {
        val source = reponse.body.source()
        source.request(REPONSE_MAX + 1)
        return if (source.buffer.size > REPONSE_MAX) "" else source.buffer.readUtf8()
    }

    /** Le texte de la réponse, seulement si Claude a fini normalement. */
    private fun lire(corps: String): ReponseIa = try {
        val o = JSONObject(corps)
        when (o.optString("stop_reason")) {
            "end_turn" -> {
                val blocs = o.getJSONArray("content")
                val textes = (0 until blocs.length()).map { blocs.getJSONObject(it) }.filter { it.optString("type") == "text" }
                // La réflexion du modèle peut précéder la réponse : seule la dernière partie de texte compte.
                textes.lastOrNull()?.getString("text")?.let { ReponseIa.Texte(it) } ?: ReponseIa.Echec(PanneIa.REPONSE_INVALIDE)
            }
            "refusal" -> ReponseIa.Echec(PanneIa.DEMANDE_REFUSEE)
            // Réponse coupée, ou qui ne tient pas dans la forme imposée : elle est jetée.
            else -> ReponseIa.Echec(PanneIa.REPONSE_INVALIDE)
        }
    } catch (_: JSONException) {
        ReponseIa.Echec(PanneIa.REPONSE_INVALIDE)
    }

    companion object {
        const val SERVICE = "https://api.anthropic.com/"
        private const val VERSION = "2026-10-21"
        private val JSON = "application/json".toMediaType()
        /** De quoi réfléchir puis répondre : la réponse elle-même est bien plus courte. */
        private const val SORTIE_MAX = 16000
        private const val REPONSE_MAX = 2L * 1024 * 1024
        /** L'outil de recherche de l'API, dans sa version simple : elle ne demande aucun autre outil. */
        const val OUTIL_WEB = "web_search_20250305"
        /** Combien de fois Claude peut reprendre une recherche qu'il a mise en pause. */
        private const val TOURS = 3

        /** Le client de l'app (TLS, certificat vérifié, aucune redirection), qui laisse à Claude le temps de lire des PDF. */
        fun clientPatient(): OkHttpClient = Dav.clientSur().newBuilder()
            .readTimeout(5, TimeUnit.MINUTES).writeTimeout(2, TimeUnit.MINUTES).callTimeout(10, TimeUnit.MINUTES).build()

        /** Ce qu'une réponse d'erreur veut dire. Le [corps] n'est lu que pour son genre d'erreur, jamais affiché. */
        internal fun panne(code: Int, corps: String): PanneIa {
            val erreur = try { JSONObject(corps).optJSONObject("error") } catch (_: JSONException) { null }
            val genre = erreur?.optString("type").orEmpty()
            val message = erreur?.optString("message").orEmpty().lowercase()
            return when {
                code == 401 || code == 403 || genre == "authentication_error" || genre == "permission_error" -> PanneIa.CLE_REFUSEE
                code == 402 || genre == "billing_error" || "credit balance" in message -> PanneIa.CREDIT_EPUISE
                code == 404 || genre == "not_found_error" -> PanneIa.MODELE_INDISPONIBLE
                code == 413 || genre == "request_too_large" || "too long" in message || "too large" in message -> PanneIa.TROP_GROS
                code == 429 && erreur?.optJSONObject("details")?.optString("error_code") == "enforced_spend_limit_reached" -> PanneIa.PLAFOND_CLAUDE
                code == 400 -> PanneIa.DEMANDE_REFUSEE
                else -> PanneIa.DEBORDEE
            }
        }
    }
}
