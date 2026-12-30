package io.github.auborddulit.magnumpa.ia

import io.github.auborddulit.magnumpa.mail.Mail
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Une question de l'assistant. [choix] : 0 à 4 réponses à toucher ; [reponse] vaut null tant qu'elle attend. */
data class Question(val id: String, val question: String, val contexte: String, val choix: List<String>, val reponse: String? = null) {
    override fun toString() = "Question(…)"

    internal fun versJson(): JSONObject =
        JSONObject().put("id", id).put("question", question).put("contexte", contexte).put("choix", JSONArray(choix)).putOpt("reponse", reponse)

    internal companion object {
        fun depuisJson(o: JSONObject) = Question(
            o.getString("id"), o.getString("question"), o.getString("contexte"), o.getJSONArray("choix").textes(),
            if (o.has("reponse")) o.getString("reponse") else null,
        )
    }
}

/**
 * Un mail préparé, jamais envoyé. [mail] : la clé du mail auquel il répond, ou vide. [avant] garde le
 * texte d'avant la dernière retouche, pour pouvoir y revenir. [regle] : l'utilisateur l'a copié.
 */
data class Brouillon(
    val id: String, val mail: String, val destinataire: String, val objet: String, val texte: String,
    val regle: Boolean = false,
    /** Quand ce texte a été déposé dans la boîte (0 : pas ce texte-là), et le dossier du dernier dépôt, même d'avant une retouche. */
    val depose: Long = 0, val dossier: String = "",
) {
    override fun toString() = "Brouillon(…)"

    /** Ce qui reste à remplir à la main avant d'envoyer. */
    val manques: Int get() = texte.split(A_COMPLETER).size - 1 + objet.split(A_COMPLETER).size - 1

    internal fun versJson(): JSONObject =
        JSONObject().put("id", id).put("mail", mail).put("destinataire", destinataire).put("objet", objet).put("texte", texte).put("regle", regle)
            .put("depose", depose).put("dossier", dossier)

    companion object {
        const val A_COMPLETER = "[À COMPLÉTER]"

        internal fun depuisJson(o: JSONObject) =
            Brouillon(o.getString("id"), o.getString("mail"), o.getString("destinataire"), o.getString("objet"), o.getString("texte"), o.optBoolean("regle"), o.optLong("depose"), o.optString("dossier"))
    }
}

/** Un devis lu par l'IA. Les montants sont recopiés tels qu'ils sont écrits : à vérifier sur le PDF. */
data class Devis(
    val fichier: String, val fournisseur: String, val date: String, val validite: String,
    val totalHt: String, val tva: String, val totalTtc: String, val conditions: String, val aVerifier: List<String>,
) {
    override fun toString() = "Devis(…)"

    internal fun versJson(): JSONObject = JSONObject()
        .put("fichier", fichier).put("fournisseur", fournisseur).put("date", date).put("validite", validite)
        .put("total_ht", totalHt).put("tva", tva).put("total_ttc", totalTtc).put("conditions", conditions).put("points_a_verifier", JSONArray(aVerifier))

    internal companion object {
        fun depuisJson(o: JSONObject) = Devis(
            o.getString("fichier"), o.getString("fournisseur"), o.getString("date"), o.getString("validite"),
            o.getString("total_ht"), o.getString("tva"), o.getString("total_ttc"), o.getString("conditions"), o.getJSONArray("points_a_verifier").textes(),
        )
    }
}

/** Pourquoi un PDF ou une photo n'est pas parti vers l'IA. L'app le dit, au lieu de tronquer en silence. */
enum class PasLu { TROP_DE_PAGES, PLUS_DE_PLACE, TROP_LOURD, ILLISIBLE, INTROUVABLE }

/** Ce qu'un fichier est devenu au dernier point : lu ([pages] pages), ou laissé de côté ([raison]). */
data class Lecture(
    /** Désigne le fichier : « f:nom » dans le dossier de la tâche, « p:clé du mail:chemin » pour une pièce jointe. */
    val ref: String, val nom: String, val pages: Int, val raison: PasLu? = null,
) {
    internal fun versJson(): JSONObject = JSONObject().put("ref", ref).put("nom", nom).put("pages", pages).putOpt("raison", raison?.name)

    companion object {
        fun duDossier(nom: String) = "f:$nom"
        fun duMail(mail: String, chemin: String) = "p:$mail:$chemin"

        internal fun depuisJson(o: JSONObject) =
            Lecture(o.getString("ref"), o.getString("nom"), o.getInt("pages"), o.optString("raison").takeIf { it.isNotEmpty() }?.let { n -> PasLu.entries.firstOrNull { it.name == n } })
    }
}

/** Le point d'une tâche : ce que l'assistant en dit, ce qu'il demande et ce qu'il a préparé. */
data class Avis(
    val quand: Long,
    val point: String,
    val prochaine: String,
    val terminee: Boolean,
    val questions: List<Question> = emptyList(),
    val brouillons: List<Brouillon> = emptyList(),
    val devis: List<Devis> = emptyList(),
    val comparaison: String = "",
    val lectures: List<Lecture> = emptyList(),
) {
    /** Jamais le contenu d'un point dans un message technique ou un journal. */
    override fun toString() = "Avis(…)"

    val ouvertes: List<Question> get() = questions.filter { it.reponse == null }

    /** Vrai quand il y avait des questions et qu'elles ont toutes une réponse : le point est à refaire. */
    val toutRepondu: Boolean get() = questions.isNotEmpty() && ouvertes.isEmpty()

    /** Les brouillons que l'utilisateur n'a pas encore copiés. */
    val prets: List<Brouillon> get() = brouillons.filterNot { it.regle }

    fun avecReponse(question: String, reponse: String?): Avis = copy(questions = questions.map { if (it.id == question) it.copy(reponse = reponse) else it })

    fun avecBrouillon(nouveau: Brouillon): Avis = copy(brouillons = brouillons.map { if (it.id == nouveau.id) nouveau else it })

    fun versJson(): JSONObject = JSONObject()
        .put("quand", quand).put("point", point).put("prochaine", prochaine).put("terminee", terminee)
        .put("questions", JSONArray(questions.map { it.versJson() })).put("brouillons", JSONArray(brouillons.map { it.versJson() }))
        .put("devis", JSONArray(devis.map { it.versJson() })).put("comparaison", comparaison)
        .put("lectures", JSONArray(lectures.map { it.versJson() }))

    companion object {
        fun depuisJson(o: JSONObject?): Avis? = try {
            o?.let {
                Avis(
                    o.getLong("quand"), o.getString("point"), o.getString("prochaine"), o.getBoolean("terminee"),
                    o.getJSONArray("questions").objets().map(Question::depuisJson), o.getJSONArray("brouillons").objets().map(Brouillon::depuisJson),
                    o.getJSONArray("devis").objets().map(Devis::depuisJson), o.getString("comparaison"),
                    o.getJSONArray("lectures").objets().map(Lecture::depuisJson),
                )
            }
        } catch (_: JSONException) {
            null
        }
    }
}

private fun JSONArray.textes(): List<String> = List(length()) { getString(it) }
private fun JSONArray.objets(): List<JSONObject> = List(length()) { getJSONObject(it) }

/** Un brouillon tel que l'IA le propose, avant que l'app ait vérifié son destinataire (règle 6). */
data class BrouillonPropose(val enReponseA: String, val destinataire: String, val objet: String, val texte: String)

/** La réponse de l'IA à une demande de point, déjà revérifiée champ par champ. */
data class Analyse(
    val point: String, val prochaine: String, val terminee: Boolean,
    val questions: List<Question>, val brouillons: List<BrouillonPropose>, val devis: List<Devis>, val comparaison: String,
) {
    override fun toString() = "Analyse(…)"

    companion object {
        const val CHOIX_MAX = 4
        const val CHOIX_LONGUEUR = 30
        private const val QUESTIONS_MAX = 6
        private const val BROUILLONS_MAX = 6
        private const val DEVIS_MAX = 12

        /**
         * Lit la réponse de l'IA. Elle doit être exactement le JSON attendu : mêmes champs, mêmes
         * genres, tailles raisonnables. Au moindre écart, null : rien n'est alors écrit (règle 10).
         * Seule tolérance : des « choix » hors gabarit (plus de 4, ou de plus de 30 caractères) sont
         * retirés, et la question se pose alors avec un champ libre.
         */
        fun lire(json: String): Analyse? = try {
            val o = JSONObject(json)
            o.exactement("point", "prochaine_action", "semble_terminee", "questions", "brouillons", "devis", "comparaison")
            Analyse(
                point = o.texte("point", 1500).also { if (it.isBlank()) throw JSONException("point vide") },
                prochaine = o.texte("prochaine_action", 600),
                terminee = o.get("semble_terminee") as? Boolean ?: throw JSONException("genre"),
                questions = o.liste("questions", QUESTIONS_MAX).mapIndexed { i, q ->
                    q.exactement("question", "contexte", "choix")
                    val texte = q.texte("question", 400).also { if (it.isBlank()) throw JSONException("question vide") }
                    val choix = q.textes("choix", 12, 200).map { it.trim() }
                    Question(
                        id = "q${i + 1}-" + Mail.empreinte(texte).take(8), question = texte, contexte = q.texte("contexte", 400),
                        choix = choix.takeIf { c -> c.size in 2..CHOIX_MAX && c.all { it.isNotEmpty() && it.length <= CHOIX_LONGUEUR } && c.distinctBy { it.lowercase() }.size == c.size }.orEmpty(),
                    )
                },
                brouillons = o.liste("brouillons", BROUILLONS_MAX).map { b ->
                    b.exactement("en_reponse_a", "destinataire", "objet", "texte")
                    BrouillonPropose(
                        b.texte("en_reponse_a", 80), b.texte("destinataire", 254).lowercase(), b.texte("objet", 300),
                        b.texte("texte", 8000, garderLesLignes = true).also { if (it.isBlank()) throw JSONException("brouillon vide") },
                    )
                },
                devis = o.liste("devis", DEVIS_MAX).map { d ->
                    d.exactement("fichier", "fournisseur", "date", "validite", "total_ht", "tva", "total_ttc", "conditions", "points_a_verifier")
                    Devis(
                        d.texte("fichier", 300), d.texte("fournisseur", 300), d.texte("date", 100), d.texte("validite", 200),
                        d.texte("total_ht", 100), d.texte("tva", 100), d.texte("total_ttc", 100), d.texte("conditions", 1500),
                        d.textes("points_a_verifier", 10, 400).map { it.trim() }.filter { it.isNotEmpty() },
                    )
                },
                comparaison = o.texte("comparaison", 2000),
            )
        } catch (_: JSONException) {
            null
        }

        /** La réponse à une demande de retouche : l'objet et le texte, rien d'autre. */
        fun lireRetouche(json: String): Pair<String, String>? = try {
            val o = JSONObject(json)
            o.exactement("objet", "texte")
            o.texte("objet", 300) to o.texte("texte", 8000, garderLesLignes = true).also { if (it.isBlank()) throw JSONException("vide") }
        } catch (_: JSONException) {
            null
        }

        private fun JSONObject.exactement(vararg noms: String) {
            if (length() != noms.size || noms.any { !has(it) }) throw JSONException("champs")
        }

        /** Un texte, et rien d'autre : ni nombre ni objet. Les caractères de commande en sont retirés. */
        private fun JSONObject.texte(nom: String, max: Int, garderLesLignes: Boolean = false): String {
            val lu = get(nom) as? String ?: throw JSONException("genre")
            if (lu.length > max) throw JSONException("trop long")
            return net(lu, garderLesLignes)
        }

        private fun JSONObject.liste(nom: String, max: Int): List<JSONObject> {
            val a = get(nom) as? JSONArray ?: throw JSONException("genre")
            if (a.length() > max) throw JSONException("trop")
            return List(a.length()) { a.get(it) as? JSONObject ?: throw JSONException("genre") }
        }

        private fun JSONObject.textes(nom: String, max: Int, longueur: Int): List<String> {
            val a = get(nom) as? JSONArray ?: throw JSONException("genre")
            if (a.length() > max) throw JSONException("trop")
            return List(a.length()) { i -> (a.get(i) as? String)?.takeIf { it.length <= longueur }?.let { net(it, false) } ?: throw JSONException("genre") }
        }

        private fun net(texte: String, garderLesLignes: Boolean): String {
            val sansCommande = texte.replace("\r\n", "\n").filter { it == '\n' || it == '\t' || !it.isISOControl() }
            return (if (garderLesLignes) sansCommande else sansCommande.replace(Regex("\\s+"), " ")).trim()
        }
    }
}
