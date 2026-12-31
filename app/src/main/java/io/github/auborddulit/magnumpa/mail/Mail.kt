package io.github.auborddulit.magnumpa.mail

import java.security.MessageDigest
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Quelqu'un qui écrit ou à qui l'on écrit : son nom affiché et son adresse, en minuscules. */
data class Correspondant(val nom: String, val adresse: String) {
    /** Jamais un nom ni une adresse dans un message technique ou un journal. */
    override fun toString() = "Correspondant(…)"

    val domaine: String get() = adresse.substringAfterLast('@', "")
}

/** Une pièce jointe qui compte : un PDF ou une photo. [chemin] dit où elle se trouve dans le mail. */
data class Piece(val nom: String, val type: String, val taille: Int, val chemin: String)

/**
 * Un mail lu sur le serveur, jamais modifié. [envoye] : c'est l'utilisateur qui l'a écrit.
 * [texte] vaut null tant que seuls les en-têtes ont été lus.
 */
data class Mail(
    val envoye: Boolean,
    val uid: Long,
    val validite: Long,
    /** L'identifiant écrit dans le mail (Message-ID), ou vide. */
    val identifiant: String,
    /** Les identifiants des mails auxquels il répond : ils le rattachent à sa conversation. */
    val cites: List<String>,
    val de: Correspondant,
    val pour: List<Correspondant>,
    val objet: String,
    val date: Long,
    val texte: String? = null,
    val pieces: List<Piece> = emptyList(),
    /** Le dossier où il est rangé, ou null s'il est dans la réception (ou dans les envoyés, si [envoye]). */
    val dossier: String? = null,
) {
    /** Jamais le contenu d'un mail dans un message technique ou un journal. */
    override fun toString() = "Mail(…)"

    /** Désigne le mail dans l'app sans rien dire de lui. */
    val cle: String = empreinte(identifiant.ifEmpty { "${dossier ?: if (envoye) "envoyes" else "reception"}/$validite/$uid" })

    /** Ceux d'en face : l'expéditeur d'un mail reçu, les destinataires d'un mail envoyé. */
    val autres: List<Correspondant> get() = if (envoye) pour else listOf(de)

    fun versJson(): JSONObject = JSONObject()
        .put("envoye", envoye).put("uid", uid).put("validite", validite).put("identifiant", identifiant)
        .put("cites", JSONArray(cites)).put("de", de.versJson()).put("pour", JSONArray(pour.map { it.versJson() }))
        .put("objet", objet).put("date", date).putOpt("texte", texte).putOpt("dossier", dossier)
        .put("pieces", JSONArray(pieces.map { JSONObject().put("nom", it.nom).put("type", it.type).put("taille", it.taille).put("chemin", it.chemin) }))

    companion object {
        fun depuisJson(o: JSONObject): Mail? = try {
            Mail(
                envoye = o.getBoolean("envoye"), uid = o.getLong("uid"), validite = o.getLong("validite"),
                identifiant = o.getString("identifiant"), cites = o.getJSONArray("cites").textes(),
                de = correspondant(o.getJSONObject("de")), pour = o.getJSONArray("pour").objets().map(::correspondant),
                objet = o.getString("objet"), date = o.getLong("date"),
                texte = if (o.has("texte")) o.getString("texte") else null,
                pieces = o.getJSONArray("pieces").objets().map { Piece(it.getString("nom"), it.getString("type"), it.getInt("taille"), it.getString("chemin")) },
                dossier = if (o.has("dossier")) o.getString("dossier") else null,
            )
        } catch (_: JSONException) {
            null
        }

        private fun Correspondant.versJson() = JSONObject().put("nom", nom).put("adresse", adresse)
        private fun correspondant(o: JSONObject) = Correspondant(o.getString("nom"), o.getString("adresse"))

        internal fun empreinte(texte: String): String =
            MessageDigest.getInstance("SHA-256").digest(texte.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
    }
}

internal fun JSONArray.textes(): List<String> = List(length()) { getString(it) }
internal fun JSONArray.objets(): List<JSONObject> = List(length()) { getJSONObject(it) }

/** Quelqu'un trouvé dans la boîte : combien de mails, et quand le dernier. */
data class Trouve(val qui: Correspondant, val mails: Int, val dernier: Long)
