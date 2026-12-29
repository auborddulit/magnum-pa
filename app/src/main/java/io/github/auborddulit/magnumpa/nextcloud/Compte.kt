package io.github.auborddulit.magnumpa.nextcloud

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONException
import org.json.JSONObject

/** Ce que donne l'adresse écrite par l'utilisateur. */
sealed interface Adresse {
    /** Une adresse en https, sans barre à la fin : « https://cloud.exemple.fr ». */
    data class Bonne(val valeur: String) : Adresse
    /** Écrite en « http:// » : l'app ne se connecte jamais sans chiffrement (règle 9). */
    data object NonChiffree : Adresse
    data object Illisible : Adresse
}

/**
 * Le compte Nextcloud. Le mot de passe d'application voyage avec lui : les deux sont chiffrés ensemble.
 * [adresse] est toujours en https (règle 9) : c'est [Compte.adresseNette] qui la fabrique.
 */
data class Compte(val adresse: String, val identifiant: String, val motDePasse: String) {
    /** Jamais le mot de passe ni l'adresse dans un message technique ou un journal. */
    override fun toString() = "Compte(…)"

    /** Pour l'affichage : « cloud.exemple.fr ». */
    val serveur: String get() = adresse.removePrefix("https://")

    fun versTexte(): String =
        JSONObject().put("adresse", adresse).put("identifiant", identifiant).put("motDePasse", motDePasse).toString()

    companion object {
        fun depuisTexte(texte: String): Compte? = try {
            val o = JSONObject(texte)
            Compte(o.getString("adresse"), o.getString("identifiant"), o.getString("motDePasse"))
                // Un compte qui ne serait pas en https n'est pas utilisé.
                .takeIf { it.adresse.startsWith("https://") }
        } catch (_: JSONException) {
            null
        }

        /** Les morceaux d'adresse qu'on recopie souvent depuis le navigateur, et qui ne font pas partie de l'adresse du Nextcloud. */
        private val PAGES = setOf("index.php", "remote.php", "apps", "login", ".well-known", "settings")

        /**
         * « cloud.exemple.fr » ou « https://cloud.exemple.fr/index.php/apps/files/ » → « https://cloud.exemple.fr ».
         * Un Nextcloud rangé dans un dossier garde ce dossier : « https://exemple.fr/nextcloud ».
         */
        fun adresseNette(saisie: String): Adresse {
            val texte = saisie.trim()
            if (texte.isEmpty() || texte.any { it.isWhitespace() }) return Adresse.Illisible
            if (texte.startsWith("http://", ignoreCase = true)) return Adresse.NonChiffree
            val complet = when {
                texte.startsWith("https://", ignoreCase = true) -> texte
                "://" in texte -> return Adresse.Illisible
                else -> "https://$texte"
            }
            val lue: HttpUrl = complet.toHttpUrlOrNull() ?: return Adresse.Illisible
            // Un identifiant ou un mot de passe dans l'adresse n'ont rien à y faire.
            if (lue.username.isNotEmpty() || lue.password.isNotEmpty()) return Adresse.Illisible
            val dossiers = lue.pathSegments.takeWhile { it !in PAGES }.filter { it.isNotEmpty() }
            val nette = HttpUrl.Builder().scheme("https").host(lue.host).port(lue.port)
                .apply { dossiers.forEach { addPathSegment(it) } }.build().toString().trimEnd('/')
            return Adresse.Bonne(nette)
        }
    }
}
