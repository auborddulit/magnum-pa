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

/** Où en est une étape de la tâche. */
enum class Stade(internal val dit: String) { FAITE("faite"), EN_COURS("en_cours"), A_VENIR("a_venir") }

/** Une étape de la tâche, du début à la fin. [detail] : qui et quand, si les données le disent. */
data class Etape(val titre: String, val detail: String, val stade: Stade) {
    override fun toString() = "Etape(…)"

    internal fun versJson(): JSONObject = JSONObject().put("titre", titre).put("detail", detail).put("stade", stade.dit)

    internal companion object {
        fun depuisJson(o: JSONObject) = Etape(o.getString("titre"), o.getString("detail"), Stade.entries.first { it.dit == o.getString("stade") })
    }
}

/** Un fichier que l'utilisateur a choisi de joindre à un brouillon. [ref] le désigne comme une [Lecture]. */
data class PieceJointe(val ref: String, val nom: String, val type: String, val taille: Long) {
    override fun toString() = "PieceJointe(…)"

    internal fun versJson(): JSONObject = JSONObject().put("ref", ref).put("nom", nom).put("type", type).put("taille", taille)

    internal companion object {
        fun depuisJson(o: JSONObject) = PieceJointe(o.getString("ref"), o.getString("nom"), o.getString("type"), o.getLong("taille"))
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
    /** Les fichiers à joindre, choisis par l'utilisateur et par lui seul. */
    val pieces: List<PieceJointe> = emptyList(),
    /** Vrai si l'utilisateur l'a fait réécrire : un nouveau point fait d'office ne doit pas l'effacer. */
    val retouche: Boolean = false,
) {
    override fun toString() = "Brouillon(…)"

    /** Ce qui reste à remplir à la main avant d'envoyer. */
    val manques: Int get() = texte.split(A_COMPLETER).size - 1 + objet.split(A_COMPLETER).size - 1

    /** Vrai si le texte annonce une pièce jointe alors que rien n'est joint : à signaler avant de déposer. */
    val pieceOubliee: Boolean get() = pieces.isEmpty() && ANNONCE.containsMatchIn(texte)

    internal fun versJson(): JSONObject =
        JSONObject().put("id", id).put("mail", mail).put("destinataire", destinataire).put("objet", objet).put("texte", texte).put("regle", regle)
            .put("depose", depose).put("dossier", dossier).put("pieces", JSONArray(pieces.map { it.versJson() })).put("retouche", retouche)

    companion object {
        const val A_COMPLETER = "[À COMPLÉTER]"
        private val ANNONCE = Regex("""\b(ci[- ]joint|(en|la|les|ma|mes) pi[èe]ces? jointes?|attached|attachments?|enclosed)""", RegexOption.IGNORE_CASE)

        internal fun depuisJson(o: JSONObject) =
            Brouillon(o.getString("id"), o.getString("mail"), o.getString("destinataire"), o.getString("objet"), o.getString("texte"), o.optBoolean("regle"), o.optLong("depose"), o.optString("dossier"),
                o.optJSONArray("pieces")?.objets().orEmpty().map(PieceJointe::depuisJson), o.optBoolean("retouche"))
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
    /** Les étapes de la tâche, du début à la fin : « Où on en est ». */
    val etapes: List<Etape> = emptyList(),
    /** Ce qu'on attend de quelqu'un d'autre, ou vide. */
    val attente: String = "",
    /** Ce que l'utilisateur doit faire lui-même, hors de l'app, ou vide. */
    val aFaire: String = "",
) {
    /** Jamais le contenu d'un point dans un message technique ou un journal. */
    override fun toString() = "Avis(…)"

    val ouvertes: List<Question> get() = questions.filter { it.reponse == null }

    /** Vrai quand il y avait des questions et qu'elles ont toutes une réponse : le point est à refaire. */
    val toutRepondu: Boolean get() = questions.isNotEmpty() && ouvertes.isEmpty()

    /** Les brouillons que l'utilisateur n'a pas encore copiés. */
    val prets: List<Brouillon> get() = brouillons.filterNot { it.regle }

    /** L'utilisateur prépare un brouillon : il l'a fait réécrire, ou il y a joint des fichiers. */
    val enPreparation: Boolean get() = prets.any { it.retouche || it.pieces.isNotEmpty() }

    /**
     * Un nouveau point refait les brouillons : les fichiers que l'utilisateur avait joints à [ancien]
     * suivent le brouillon qui répond au même mail, pour la même personne.
     */
    internal fun avecPiecesDe(ancien: Avis?): Avis = copy(
        brouillons = brouillons.map { b ->
            val avant = ancien?.brouillons?.firstOrNull { it.depose == 0L && it.mail == b.mail && it.destinataire == b.destinataire }
            if (avant == null) b else b.copy(pieces = avant.pieces)
        },
    )

    fun avecReponse(question: String, reponse: String?): Avis = copy(questions = questions.map { if (it.id == question) it.copy(reponse = reponse) else it })

    fun avecBrouillon(nouveau: Brouillon): Avis = copy(brouillons = brouillons.map { if (it.id == nouveau.id) nouveau else it })

    fun versJson(): JSONObject = JSONObject()
        .put("quand", quand).put("point", point).put("prochaine", prochaine).put("terminee", terminee)
        .put("questions", JSONArray(questions.map { it.versJson() })).put("brouillons", JSONArray(brouillons.map { it.versJson() }))
        .put("devis", JSONArray(devis.map { it.versJson() })).put("comparaison", comparaison)
        .put("lectures", JSONArray(lectures.map { it.versJson() }))
        .put("etapes", JSONArray(etapes.map { it.versJson() })).put("attente", attente).put("a_faire", aFaire)

    companion object {
        fun depuisJson(o: JSONObject?): Avis? = try {
            o?.let {
                Avis(
                    o.getLong("quand"), o.getString("point"), o.getString("prochaine"), o.getBoolean("terminee"),
                    o.getJSONArray("questions").objets().map(Question::depuisJson), o.getJSONArray("brouillons").objets().map(Brouillon::depuisJson),
                    o.getJSONArray("devis").objets().map(Devis::depuisJson), o.getString("comparaison"),
                    o.getJSONArray("lectures").objets().map(Lecture::depuisJson),
                    // Un point gardé par une version d'avant ne dit pas encore où on en est.
                    o.optJSONArray("etapes")?.objets().orEmpty().map(Etape::depuisJson), o.optString("attente"), o.optString("a_faire"),
                )
            }
        } catch (_: JSONException) {
            null
        } catch (_: NoSuchElementException) {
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
    val etapes: List<Etape>, val attente: String, val aFaire: String,
) {
    override fun toString() = "Analyse(…)"

    companion object {
        const val CHOIX_MAX = 4
        const val CHOIX_LONGUEUR = 30
        private const val QUESTIONS_MAX = 6
        private const val BROUILLONS_MAX = 6
        private const val DEVIS_MAX = 12
        private const val ETAPES_MAX = 10

        /**
         * Lit la réponse de l'IA. Elle doit être exactement le JSON attendu : mêmes champs, mêmes
         * genres, tailles raisonnables. Au moindre écart, null : rien n'est alors écrit (règle 10).
         * Seule tolérance : des « choix » hors gabarit (plus de 4, ou de plus de 30 caractères) sont
         * retirés, et la question se pose alors avec un champ libre.
         */
        fun lire(json: String): Analyse? = try {
            val o = JSONObject(json)
            o.exactement("point", "prochaine_action", "semble_terminee", "questions", "brouillons", "devis", "comparaison", "etapes", "attente", "a_faire")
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
                etapes = o.liste("etapes", ETAPES_MAX).map { e ->
                    e.exactement("titre", "detail", "stade")
                    val stade = e.get("stade")
                    Etape(
                        e.texte("titre", 120).also { if (it.isBlank()) throw JSONException("étape vide") }, e.texte("detail", 160),
                        Stade.entries.firstOrNull { it.dit == stade } ?: throw JSONException("stade"),
                    )
                },
                attente = o.texte("attente", 300),
                aFaire = o.texte("a_faire", 300),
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
