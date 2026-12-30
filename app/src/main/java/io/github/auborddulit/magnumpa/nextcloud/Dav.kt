package io.github.auborddulit.magnumpa.nextcloud

import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import okhttp3.ConnectionSpec
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Pourquoi le Nextcloud n'a pas pu être lu. Rien n'est alors écrit, nulle part (règle 10). */
enum class Panne {
    IDENTIFIANTS_REFUSES, ACCES_REFUSE, SERVEUR_INTROUVABLE, SERVEUR_MUET, SANS_RESEAU,
    CERTIFICAT_REFUSE, CHIFFREMENT_IMPOSSIBLE,
    /** Le serveur répond, mais ce n'est pas un Nextcloud, ou pas à cette adresse. */
    PAS_UN_NEXTCLOUD,
    /** Le serveur renvoie vers une autre adresse : le mot de passe n'y est pas envoyé. */
    RENVOIE_AILLEURS,
    /** En maintenance, ou trop de demandes. */
    SERVEUR_OCCUPE,
    /** La liste choisie n'existe plus. */
    LISTE_INTROUVABLE,
    REPONSE_ILLISIBLE,
    /** Le téléphone n'a pas pu garder ce qui a été lu. */
    STOCKAGE,
    /** Le Nextcloud n'a plus de place pour ranger un fichier. */
    PLUS_DE_PLACE,
    /** Ce serveur ne propose pas la connexion par le navigateur. */
    NAVIGATEUR_IMPOSSIBLE,
    /** L'accord n'a pas été donné dans le navigateur avant la fin du délai. */
    ACCORD_TROP_TARD,
    AUTRE,
}

/** Ce qui est demandé au Nextcloud réussit avec une valeur, ou rate avec une [Panne]. */
sealed interface Resultat<out T> {
    data class Reussi<T>(val valeur: T) : Resultat<T>
    data class Rate(val panne: Panne) : Resultat<Nothing>
}

/** Un échec, entre les fonctions de ce dossier seulement. [INTROUVABLE] : l'adresse demandée n'existe pas (404). */
internal class EchecDav(val panne: Panne?, val introuvable: Boolean = false) : Exception() {
    companion object {
        fun introuvable() = EchecDav(null, introuvable = true)
    }
}

internal class Reponse(val adresse: HttpUrl, val corps: String)

/**
 * La réponse à une demande sur un fichier. [octets] vaut null si le contenu dépasse la taille admise.
 * [etiquette] : le repère de version que le serveur donne à ce qu'il vient de renvoyer.
 */
internal class Brut(val code: Int, val octets: ByteArray?, val etiquette: String? = null)

/**
 * Les demandes WebDAV (PROPFIND, REPORT) au Nextcloud du compte.
 * - Toujours en https, avec vérification du certificat et du nom du serveur (règle 9).
 * - Le mot de passe ne part que vers le serveur du compte : une redirection vers un autre
 *   serveur, ou vers une adresse non chiffrée, arrête tout.
 */
class Dav(private val client: OkHttpClient = clientSur(), private val agent: String = "MagnumPA") {

    internal fun demander(compte: Compte, methode: String, adresse: HttpUrl, profondeur: Int, corps: String): Reponse =
        suivre(compte, adresse, { Request.Builder().method(methode, corps.toRequestBody(XML)).header("Depth", profondeur.toString()) }) { reponse, cible ->
            when (reponse.code) {
                207 -> Reponse(cible, texteBorne(reponse))
                401 -> throw EchecDav(Panne.IDENTIFIANTS_REFUSES)
                403 -> throw EchecDav(Panne.ACCES_REFUSE)
                404 -> throw EchecDav.introuvable()
                429, 503 -> throw EchecDav(Panne.SERVEUR_OCCUPE)
                200, 405, 501 -> throw EchecDav(Panne.PAS_UN_NEXTCLOUD)
                else -> throw EchecDav(Panne.AUTRE)
            }
        }

    /**
     * Une demande sur un fichier ou un dossier (GET, PUT, MKCOL). Rend le code de la réponse et son
     * contenu, ou null s'il pèse plus de [max] octets. Les refus qui valent pour tout le compte
     * (mot de passe, accès, serveur occupé ou plein) arrêtent tout.
     */
    internal fun envoyer(
        compte: Compte, methode: String, adresse: HttpUrl, entetes: Map<String, String> = emptyMap(),
        corps: ByteArray? = null, type: String? = null, max: Long = 0,
    ): Brut = suivre(compte, adresse, { Request.Builder().method(methode, corps?.toRequestBody(type?.toMediaTypeOrNull())).apply { entetes.forEach { (nom, valeur) -> header(nom, valeur) } } }) { reponse, _ ->
        when (reponse.code) {
            401 -> throw EchecDav(Panne.IDENTIFIANTS_REFUSES)
            403 -> throw EchecDav(Panne.ACCES_REFUSE)
            429, 503 -> throw EchecDav(Panne.SERVEUR_OCCUPE)
            507 -> throw EchecDav(Panne.PLUS_DE_PLACE)
            else -> {
                val source = reponse.body.source()
                source.request(max + 1)
                Brut(reponse.code, if (source.buffer.size > max) null else source.buffer.readByteArray(), reponse.header("ETag"))
            }
        }
    }

    /**
     * Envoie une demande au serveur du compte, et à lui seul : chaque redirection est vérifiée avant
     * d'être suivie, et le mot de passe ne part jamais ailleurs ni sans chiffrement.
     */
    private fun <T> suivre(compte: Compte, adresse: HttpUrl, demande: () -> Request.Builder, lire: (okhttp3.Response, HttpUrl) -> T): T {
        val serveur = compte.adresse.toHttpUrl()
        var cible = adresse
        try {
            repeat(REDIRECTIONS + 1) {
                if (!cible.isHttps || cible.host != serveur.host || cible.port != serveur.port) throw EchecDav(Panne.RENVOIE_AILLEURS)
                val prete = demande().url(cible)
                    .header("Authorization", Credentials.basic(compte.identifiant, compte.motDePasse, Charsets.UTF_8))
                    .header("User-Agent", agent)
                    .build()
                client.newCall(prete).execute().use { reponse ->
                    when (reponse.code) {
                        301, 302, 303, 307, 308 -> cible = reponse.header("Location")?.let { cible.resolve(it) } ?: throw EchecDav(Panne.PAS_UN_NEXTCLOUD)
                        else -> return lire(reponse, cible)
                    }
                }
            }
            throw EchecDav(Panne.PAS_UN_NEXTCLOUD) // trop de redirections
        } catch (e: IOException) {
            throw EchecDav(panneDeLiaison(e))
        }
    }

    private fun texteBorne(reponse: okhttp3.Response): String {
        val source = reponse.body.source()
        source.request(TAILLE_MAX + 1)
        if (source.buffer.size > TAILLE_MAX) throw EchecDav(Panne.REPONSE_ILLISIBLE)
        return source.buffer.readUtf8()
    }

    companion object {
        private val XML = "application/xml; charset=utf-8".toMediaType()
        private const val REDIRECTIONS = 5
        /** Une liste de tâches ne pèse jamais autant : au-delà, la réponse n'est pas lue. */
        private const val TAILLE_MAX = 16L * 1024 * 1024

        /**
         * Le client de l'app : liaisons chiffrées seulement, certificats vérifiés par Android, et
         * aucune redirection suivie d'office (c'est [demander] qui les vérifie une à une).
         */
        fun clientSur(): OkHttpClient = OkHttpClient.Builder()
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
            .followRedirects(false).followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()
    }
}

/** Les pannes de liaison, de celle qui en dit le plus à celle qui en dit le moins. */
private val GRAVITE = listOf(
    Panne.CERTIFICAT_REFUSE, Panne.CHIFFREMENT_IMPOSSIBLE, Panne.SERVEUR_MUET, Panne.SERVEUR_INTROUVABLE, Panne.SANS_RESEAU,
)

/**
 * Pourquoi la liaison a raté. Un serveur a souvent deux adresses (ancienne et nouvelle génération).
 * Quand les deux essais ratent, chacun a sa raison : on garde celle qui en dit le plus. Un certificat
 * refusé par l'adresse qui répond compte plus qu'une autre adresse restée muette.
 */
internal fun panneDeLiaison(e: IOException): Panne =
    (listOf<Throwable>(e) + e.suppressed).filterIsInstance<IOException>().map(::panneSeule).minBy { GRAVITE.indexOf(it) }

private fun panneSeule(e: IOException): Panne = when (e) {
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> Panne.SERVEUR_INTROUVABLE
    is SSLPeerUnverifiedException -> Panne.CERTIFICAT_REFUSE
    is SSLHandshakeException -> if (generateSequence<Throwable>(e) { it.cause }.any { it is CertificateException }) Panne.CERTIFICAT_REFUSE else Panne.CHIFFREMENT_IMPOSSIBLE
    is SSLException -> Panne.CHIFFREMENT_IMPOSSIBLE
    is InterruptedIOException -> Panne.SERVEUR_MUET // délai dépassé
    else -> Panne.SANS_RESEAU
}
