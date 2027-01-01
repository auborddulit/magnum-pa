package io.github.auborddulit.magnumpa.ia

import io.github.auborddulit.magnumpa.nextcloud.Dav
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.json.JSONArray
import org.json.JSONObject

/**
 * Un faux service Claude pour les essais, sur l'ordinateur, en https avec un certificat d'essai.
 * Il ne réfléchit pas : il rend les réponses qu'on lui a préparées. Tout y est inventé.
 */
class FauxClaude : AutoCloseable {
    private val autorite = HeldCertificate.Builder().certificateAuthority(0).commonName("Autorité d'essai").build()
    private val certificat = HeldCertificate.Builder().signedBy(autorite).addSubjectAlternativeName("localhost").build()
    val serveur = MockWebServer()

    /** Ce que le service a reçu sur « /v1/messages », dans l'ordre. */
    val demandes = mutableListOf<JSONObject>()
    val chemins = mutableListOf<String>()
    val enTetes = mutableListOf<okhttp3.Headers>()
    /** Les réponses à donner, dans l'ordre ; une fois la file vide, [habituelle]. */
    val file = ArrayDeque<MockResponse>()
    var habituelle: MockResponse = message(point())

    init {
        serveur.useHttps(HandshakeCertificates.Builder().heldCertificate(certificat).build().sslSocketFactory())
        serveur.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = synchronized(demandes) {
                chemins += "${request.method} ${request.url.encodedPath}"
                enTetes += request.headers
                if (request.headers["x-api-key"] != CLE) return erreur(401, "authentication_error", "invalid x-api-key")
                when (request.url.encodedPath) {
                    "/v1/models" -> MockResponse.Builder().code(200).body("""{"data":[],"has_more":false}""").build()
                    "/v1/messages" -> {
                        demandes += JSONObject(request.body?.utf8().orEmpty())
                        file.removeFirstOrNull() ?: habituelle
                    }
                    else -> MockResponse(code = 404)
                }
            }
        }
        serveur.start()
    }

    fun client(): OkHttpClient {
        val confiance = HandshakeCertificates.Builder().addTrustedCertificate(autorite.certificate).build()
        return Dav.clientSur().newBuilder().sslSocketFactory(confiance.sslSocketFactory(), confiance.trustManager).build()
    }

    fun claude() = ClientClaude(client(), serveur.url("/"))

    /** Le texte des données envoyées avec la demande n° [i] : son dernier bloc. */
    fun donnees(i: Int = demandes.lastIndex): String = blocs(i).last().getString("text")

    fun blocs(i: Int = demandes.lastIndex): List<JSONObject> =
        demandes[i].getJSONArray("messages").getJSONObject(0).getJSONArray("content").let { a -> List(a.length()) { a.getJSONObject(it) } }

    override fun close() = serveur.close()

    companion object {
        const val CLE = "sk-ant-cle-inventee-pour-les-essais"

        /** Une réponse normale de l'API : un peu de réflexion, puis le texte. */
        fun message(texte: String, fin: String = "end_turn"): MockResponse = MockResponse.Builder().code(200).body(
            JSONObject().put("type", "message").put("role", "assistant").put("stop_reason", fin)
                .put("content", JSONArray().put(JSONObject().put("type", "thinking").put("thinking", "")).put(JSONObject().put("type", "text").put("text", texte)))
                .toString(),
        ).build()

        fun erreur(code: Int, genre: String, message: String, details: JSONObject? = null): MockResponse = MockResponse.Builder().code(code).body(
            JSONObject().put("type", "error").put("error", JSONObject().put("type", genre).put("message", message).putOpt("details", details)).toString(),
        ).build()

        fun question(question: String, contexte: String = "", vararg choix: String): JSONObject =
            JSONObject().put("question", question).put("contexte", contexte).put("choix", JSONArray(choix.toList()))

        fun brouillon(enReponseA: String, destinataire: String, objet: String = "Re: Demande", texte: String = "Bonjour,\n\nMerci.\n\nCordialement,\n[À COMPLÉTER]"): JSONObject =
            JSONObject().put("en_reponse_a", enReponseA).put("destinataire", destinataire).put("objet", objet).put("texte", texte)

        fun devis(fichier: String, fournisseur: String, ttc: String): JSONObject = JSONObject()
            .put("fichier", fichier).put("fournisseur", fournisseur).put("date", "7 janvier 2027").put("validite", "31 janvier 2027")
            .put("total_ht", "7 016,67 €").put("tva", "20 %").put("total_ttc", ttc).put("conditions", "Acompte de 30 %.")
            .put("points_a_verifier", JSONArray(listOf("La dépose n'apparaît pas.")))

        /** Un professionnel trouvé sur le Web, tel que l'IA doit le rendre. Tout est inventé. */
        fun contact(nom: String, source: String, mail: String = "", site: String = "", telephone: String = "", activite: String = "Couverture, zinguerie", lieu: String = "Vannes", pourquoi: String = "Annonce des travaux en zinc."): JSONObject =
            JSONObject().put("nom", nom).put("activite", activite).put("lieu", lieu).put("site", site).put("mail", mail).put("telephone", telephone).put("source", source).put("pourquoi", pourquoi)

        fun trouvaille(vararg contacts: JSONObject, limites: String = "Je n'ai pas pu vérifier leurs assurances ni leurs délais."): String =
            JSONObject().put("contacts", JSONArray(contacts.toList())).put("limites", limites).toString()

        /**
         * La réponse de l'API à une recherche sur le Web : ce que Claude a demandé au moteur, les [pages]
         * que le moteur a rendues, puis le texte. [fin] vaut « pause_turn » quand Claude s'arrête en route.
         */
        fun recherche(texte: String?, pages: List<String>, fin: String = "end_turn", requetes: Int = 1): MockResponse {
            val blocs = JSONArray()
                .put(JSONObject().put("type", "server_tool_use").put("id", "srvtoolu_essai").put("name", "web_search").put("input", JSONObject().put("query", "couvreur zinc")))
                .put(
                    JSONObject().put("type", "web_search_tool_result").put("tool_use_id", "srvtoolu_essai")
                        .put("content", JSONArray(pages.map { JSONObject().put("type", "web_search_result").put("url", it).put("title", "Page d'essai").put("encrypted_content", "…") })),
                )
            if (texte != null) blocs.put(JSONObject().put("type", "text").put("text", texte))
            return MockResponse.Builder().code(200).body(
                JSONObject().put("type", "message").put("role", "assistant").put("stop_reason", fin).put("content", blocs)
                    .put("usage", JSONObject().put("server_tool_use", JSONObject().put("web_search_requests", requetes))).toString(),
            ).build()
        }

        /** Le JSON d'un point, tel que l'IA doit le rendre. */
        fun etape(titre: String, detail: String = "", stade: String = "a_venir"): JSONObject = JSONObject().put("titre", titre).put("detail", detail).put("stade", stade)

        fun point(
            point: String = "Deux devis reçus. Il te reste à choisir.", prochaine: String = "Choisir une offre.", terminee: Boolean = false,
            questions: List<JSONObject> = emptyList(), brouillons: List<JSONObject> = emptyList(), devis: List<JSONObject> = emptyList(), comparaison: String = "",
            etapes: List<JSONObject> = emptyList(), attente: String = "", aFaire: String = "",
        ): String = JSONObject()
            .put("point", point).put("prochaine_action", prochaine).put("semble_terminee", terminee)
            .put("questions", JSONArray(questions)).put("brouillons", JSONArray(brouillons)).put("devis", JSONArray(devis)).put("comparaison", comparaison)
            .put("etapes", JSONArray(etapes)).put("attente", attente).put("a_faire", aFaire)
            .toString()
    }
}
