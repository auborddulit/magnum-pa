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

        /** Le JSON d'un point, tel que l'IA doit le rendre. */
        fun point(
            point: String = "Deux devis reçus. Il te reste à choisir.", prochaine: String = "Choisir une offre.", terminee: Boolean = false,
            questions: List<JSONObject> = emptyList(), brouillons: List<JSONObject> = emptyList(), devis: List<JSONObject> = emptyList(), comparaison: String = "",
        ): String = JSONObject()
            .put("point", point).put("prochaine_action", prochaine).put("semble_terminee", terminee)
            .put("questions", JSONArray(questions)).put("brouillons", JSONArray(brouillons)).put("devis", JSONArray(devis)).put("comparaison", comparaison)
            .toString()
    }
}
