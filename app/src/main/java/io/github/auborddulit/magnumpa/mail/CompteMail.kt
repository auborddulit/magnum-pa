package io.github.auborddulit.magnumpa.mail

import org.json.JSONException
import org.json.JSONObject

/** La façon de chiffrer la liaison. Il n'y a volontairement aucun choix sans chiffrement (règle 9). */
enum class Securite(val libelle: String, val port: Int) {
    /** Chiffrée dès le premier octet. */
    TLS("SSL/TLS", 993),
    /** Ouverte en clair, puis chiffrée avant toute information personnelle, sinon abandonnée. */
    STARTTLS("STARTTLS", 143),
}

/** La boîte mail lue. Le mot de passe voyage avec elle : les deux sont chiffrés ensemble. Repris de John McClean. */
data class CompteMail(
    val adresse: String,
    val identifiant: String,
    val serveur: String,
    val port: Int,
    val motDePasse: String,
    val securite: Securite = Securite.TLS,
) {
    /** Jamais le mot de passe ni l'adresse dans un message technique ou un journal. */
    override fun toString() = "CompteMail(…)"

    fun versTexte(): String = JSONObject()
        .put("adresse", adresse).put("identifiant", identifiant)
        .put("serveur", serveur).put("port", port).put("motDePasse", motDePasse)
        .put("securite", securite.name)
        .toString()

    companion object {
        fun depuisTexte(texte: String): CompteMail? = try {
            val o = JSONObject(texte)
            CompteMail(
                adresse = o.getString("adresse"), identifiant = o.getString("identifiant"),
                serveur = o.getString("serveur"), port = o.getInt("port"),
                motDePasse = o.getString("motDePasse"),
                securite = if (o.optString("securite") == Securite.STARTTLS.name) Securite.STARTTLS else Securite.TLS,
            )
        } catch (_: JSONException) {
            null
        }

        /** « contact@exemple.fr » → « imap.exemple.fr ». Vide tant que l'adresse n'est pas complète. */
        fun serveurPropose(adresse: String): String {
            val domaine = adresse.trim().substringAfter('@', "")
            return if (domaine.contains('.') && !domaine.endsWith('.')) "imap.$domaine" else ""
        }
    }
}
