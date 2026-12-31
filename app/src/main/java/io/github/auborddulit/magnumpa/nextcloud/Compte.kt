package io.github.auborddulit.magnumpa.nextcloud

import org.json.JSONException
import org.json.JSONObject

/**
 * Le compte Nextcloud. Le mot de passe d'application voyage avec lui : les deux sont chiffrés ensemble.
 * [adresse] est toujours en https (règle 9) : le kit n'en accepte pas d'autre.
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
    }
}
