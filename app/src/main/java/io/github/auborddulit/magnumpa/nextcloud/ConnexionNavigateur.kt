package io.github.auborddulit.magnumpa.nextcloud

import java.io.IOException
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject

/**
 * Une connexion par le navigateur commencée : la [page] à ouvrir dans le navigateur, et le
 * [guichet] où demander, avec le [jeton], si l'accord a été donné. Valable jusqu'à [fin].
 * Les trois adresses sont toujours en https et sur le même serveur que [adresse].
 */
data class Attente(val adresse: String, val page: String, val guichet: String, val jeton: String, val fin: Long) {
    /** Jamais le jeton ni l'adresse dans un message technique ou un journal. */
    override fun toString() = "Attente(…)"

    fun versTexte(): String = JSONObject().put("adresse", adresse).put("page", page).put("guichet", guichet)
        .put("jeton", jeton).put("fin", fin).toString()

    companion object {
        fun depuisTexte(texte: String): Attente? = try {
            val o = JSONObject(texte)
            Attente(o.getString("adresse"), o.getString("page"), o.getString("guichet"), o.getString("jeton"), o.getLong("fin"))
                .takeIf { a ->
                    val serveur = a.adresse.toHttpUrlOrNull()
                    serveur != null && serveur.isHttps && listOf(a.page, a.guichet).all { it.toHttpUrlOrNull()?.memeServeur(serveur) == true }
                }
        } catch (_: JSONException) {
            null
        }
    }
}

/** Ce que répond le guichet. */
sealed interface Accord {
    /** L'accord est donné : Nextcloud a créé un mot de passe d'application pour l'app. */
    data class Donne(val compte: Compte) : Accord
    data object EnAttente : Accord
    data class Rate(val panne: Panne) : Accord
}

/**
 * La connexion par le navigateur (« Login Flow v2 » de Nextcloud) : l'app demande une page de
 * connexion, l'utilisateur s'y connecte dans son navigateur et touche « Autoriser l'accès », puis
 * Nextcloud remet à l'app un mot de passe d'application créé pour elle. Le mot de passe du compte
 * n'entre jamais dans l'app.
 * - Toujours en https, certificat vérifié (règle 9).
 * - L'app ne parle qu'au serveur dont l'adresse a été écrite : une page ou un guichet annoncés
 *   sur un autre serveur arrêtent tout, et le jeton n'y est jamais envoyé.
 */
class ConnexionNavigateur(
    private val client: OkHttpClient = Dav.clientSur(),
    /** Le nom sous lequel l'accès apparaît dans Nextcloud : Paramètres, Sécurité, « Appareils et sessions ». */
    private val agent: String = AGENT,
    private val maintenant: () -> Long = System::currentTimeMillis,
) {

    /** Demande une page de connexion au Nextcloud d'[adresse] (« https://cloud.exemple.fr »). */
    fun commencer(adresse: String): Resultat<Attente> {
        val serveur = adresse.toHttpUrl()
        var cible = "$adresse/index.php/login/v2".toHttpUrl()
        try {
            repeat(REDIRECTIONS + 1) {
                if (!cible.memeServeur(serveur)) return Resultat.Rate(Panne.RENVOIE_AILLEURS)
                val demande = Request.Builder().url(cible).post(ByteArray(0).toRequestBody())
                    .header("User-Agent", agent).header("Accept", "application/json").build()
                client.newCall(demande).execute().use { reponse ->
                    when (reponse.code) {
                        200 -> return lireLaPage(adresse, serveur, reponse)
                        301, 302, 307, 308 ->
                            cible = reponse.header("Location")?.let { cible.resolve(it) } ?: return Resultat.Rate(Panne.PAS_UN_NEXTCLOUD)
                        429, 503 -> return Resultat.Rate(Panne.SERVEUR_OCCUPE)
                        // Un vieux Nextcloud, un autre logiciel, ou une connexion par le navigateur coupée.
                        303, 400, 403, 404, 405, 501 -> return Resultat.Rate(Panne.NAVIGATEUR_IMPOSSIBLE)
                        else -> return Resultat.Rate(Panne.AUTRE)
                    }
                }
            }
            return Resultat.Rate(Panne.PAS_UN_NEXTCLOUD) // trop de redirections
        } catch (e: IOException) {
            return Resultat.Rate(panneDeLiaison(e))
        }
    }

    private fun lireLaPage(adresse: String, serveur: HttpUrl, reponse: Response): Resultat<Attente> {
        val (page, guichet, jeton) = try {
            val o = JSONObject(texteBorne(reponse) ?: return Resultat.Rate(Panne.NAVIGATEUR_IMPOSSIBLE))
            val guichet = o.getJSONObject("poll")
            Triple(o.getString("login"), guichet.getString("endpoint"), guichet.getString("token"))
        } catch (_: JSONException) {
            // Une page Web à la place de la réponse attendue : ce n'est pas la connexion par le navigateur.
            return Resultat.Rate(Panne.NAVIGATEUR_IMPOSSIBLE)
        }
        val pageSure = surLeServeur(page, serveur) ?: return Resultat.Rate(Panne.RENVOIE_AILLEURS)
        val guichetSur = surLeServeur(guichet, serveur) ?: return Resultat.Rate(Panne.RENVOIE_AILLEURS)
        if (jeton.isBlank()) return Resultat.Rate(Panne.REPONSE_ILLISIBLE)
        return Resultat.Reussi(Attente(adresse, pageSure.toString(), guichetSur.toString(), jeton, maintenant() + DUREE))
    }

    /**
     * L'adresse annoncée par le serveur, si elle est bien chez lui. Un Nextcloud mal réglé derrière
     * un relais annonce parfois « http:// » : on garde alors le chemin, mais toujours en https et
     * sur le serveur écrit par l'utilisateur. Un autre serveur, ou un autre port en https : null.
     */
    private fun surLeServeur(annoncee: String, serveur: HttpUrl): HttpUrl? {
        val lue = annoncee.toHttpUrlOrNull() ?: return null
        if (lue.host != serveur.host || lue.username.isNotEmpty() || lue.password.isNotEmpty()) return null
        return if (lue.isHttps) lue.takeIf { it.port == serveur.port } else lue.newBuilder().scheme("https").port(serveur.port).build()
    }

    /** Demande au guichet si l'accord a été donné. À n'appeler que pour une [attente] encore valable. */
    fun demander(attente: Attente): Accord {
        val serveur = attente.adresse.toHttpUrl()
        val cible = attente.guichet.toHttpUrlOrNull()?.takeIf { it.memeServeur(serveur) } ?: return Accord.Rate(Panne.RENVOIE_AILLEURS)
        val demande = Request.Builder().url(cible).post(FormBody.Builder().add("token", attente.jeton).build())
            .header("User-Agent", agent).header("Accept", "application/json").build()
        return try {
            client.newCall(demande).execute().use { reponse ->
                when (reponse.code) {
                    200 -> try {
                        val o = JSONObject(texteBorne(reponse) ?: return Accord.Rate(Panne.REPONSE_ILLISIBLE))
                        val identifiant = o.getString("loginName")
                        val motDePasse = o.getString("appPassword")
                        if (identifiant.isBlank() || motDePasse.isEmpty()) return Accord.Rate(Panne.REPONSE_ILLISIBLE)
                        // Le compte garde l'adresse écrite par l'utilisateur, pas celle que la réponse annonce.
                        Accord.Donne(Compte(attente.adresse, identifiant, motDePasse))
                    } catch (_: JSONException) {
                        Accord.Rate(Panne.REPONSE_ILLISIBLE)
                    }
                    404 -> Accord.EnAttente
                    429, 503 -> Accord.Rate(Panne.SERVEUR_OCCUPE)
                    else -> Accord.Rate(Panne.AUTRE)
                }
            }
        } catch (e: IOException) {
            Accord.Rate(panneDeLiaison(e))
        }
    }

    private fun texteBorne(reponse: Response): String? {
        val source = reponse.body.source()
        source.request(TAILLE_MAX + 1)
        return if (source.buffer.size > TAILLE_MAX) null else source.buffer.readUtf8()
    }

    companion object {
        const val AGENT = "Magnum P.A."
        /** Nextcloud garde une demande de connexion 20 minutes. */
        const val DUREE = 20 * 60 * 1000L
        private const val REDIRECTIONS = 5
        private const val TAILLE_MAX = 64L * 1024
    }
}

/** Vrai si cette adresse est en https, sur le même serveur et le même port que [serveur]. */
internal fun HttpUrl.memeServeur(serveur: HttpUrl): Boolean = isHttps && host == serveur.host && port == serveur.port
