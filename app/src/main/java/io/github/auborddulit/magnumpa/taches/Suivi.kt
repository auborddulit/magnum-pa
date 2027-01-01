package io.github.auborddulit.magnumpa.taches

import android.content.Context
import io.github.auborddulit.magnumpa.coffre.Chiffre
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Avis
import io.github.auborddulit.magnumpa.ia.Question
import io.github.auborddulit.magnumpa.ia.Trouvaille
import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.mail.Correspondant
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.mail.Trouve
import io.github.auborddulit.magnumpa.nextcloud.Fichier
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Un mot du titre d'une tâche, et le nombre de mails de la boîte qui en parlent. */
data class MotCompte(val mot: String, val mails: Int)

/** Ce que l'utilisateur a dit pour corriger ou préciser une tâche. Elle vaut jusqu'à ce qu'il la retire. */
data class Remarque(
    val id: String, val texte: String, val quand: Long,
    /** Vrai une fois que le dernier point en tient compte. */
    val prise: Boolean = false,
) {
    override fun toString() = "Remarque(…)"
}

/**
 * Ce que l'app sait d'une tâche, en plus de la tâche elle-même : ses liens, choisis par
 * l'utilisateur, et ce que le dernier passage a trouvé avec eux. Tout reste sur le téléphone.
 */
data class Suivi(
    val cle: String,
    val liens: Liens = Liens(),
    /** Les identifiants des conversations écartées : elles ne reviennent plus pour cette tâche, ni leurs réponses. */
    val ecartes: Set<String> = emptySet(),
    /** Le dossier de la tâche dans `Assistant-IA/`, fixé dès qu'il existe : renommer la tâche ne le change plus. */
    val dossier: String? = null,
    /** Les clés des mails liés, les plus récents d'abord. */
    val mails: List<String> = emptyList(),
    /** Le nombre de PDF et de photos joints à ces mails. */
    val jointes: Int = 0,
    /** Ceux qui ont écrit sur le sujet sans être rattachés. */
    val autres: List<Trouve> = emptyList(),
    /** Pour une tâche sans lien : les mots de son titre que la boîte connaît. */
    val mots: List<MotCompte> = emptyList(),
    /** Les PDF et les photos du dossier de la tâche. */
    val fichiers: List<Fichier> = emptyList(),
    /** Quand la boîte a été lue pour cette tâche, ou 0. */
    val cherche: Long = 0,
    /** La date du mail lié le plus récent, ou 0. */
    val dernierMail: Long = 0,
    /** Le dernier point de l'assistant, ou null s'il n'y en a pas encore. */
    val avis: Avis? = null,
    /** L'empreinte de ce qui est parti vers l'IA pour ce point : tant qu'elle ne change pas, aucun nouvel appel. */
    val empreinte: String = "",
    /** Les questions des points d'avant et leurs réponses, les plus récentes d'abord. */
    val anciennes: List<Question> = emptyList(),
    /** Pour une tâche reliée par des mots seuls : l'utilisateur a vu les mails trouvés et dit « Oui, lis-les ». */
    val lisTout: Boolean = false,
    /** Vrai dès que l'utilisateur a touché aux liens sur ce téléphone : ceux de la note ne sont alors plus repris. */
    val touche: Boolean = false,
    /** La dernière recherche sur le Web faite pour cette tâche, à la demande de l'utilisateur. */
    val recherche: Trouvaille? = null,
    /** Les remarques de l'utilisateur sur cette tâche, de la plus ancienne à la plus récente. */
    val remarques: List<Remarque> = emptyList(),
    /** L'empreinte du dernier point raté, et quand : à l'ouverture de l'app, le même n'est pas redemandé aussitôt. */
    val echec: String = "", val echecLe: Long = 0,
) {
    /** Jamais le contenu d'un suivi dans un message technique ou un journal. */
    override fun toString() = "Suivi(…)"

    /** Quand il s'est passé quelque chose pour cette tâche : son dernier mail, ou son dernier fichier. */
    val activite: Long get() = maxOf(dernierMail, fichiers.maxOfOrNull { it.modifie } ?: 0)

    /**
     * Vrai si la tâche peut partir vers l'IA : elle a un lien, et, s'il n'y a que des mots, soit
     * aucun mail trouvé, soit l'accord de l'utilisateur après les avoir vus.
     */
    val prete: Boolean get() = !liens.vide && (liens.aQuelquUn || lisTout || mails.isEmpty())

    /** Vrai si des mails ramenés par des mots seuls attendent d'être vus avant de partir vers l'IA. */
    val aConfirmer: Boolean get() = !liens.vide && !prete

    /** Vrai si l'utilisateur a fait une remarque dont le dernier point ne tient pas encore compte. */
    val aReprendre: Boolean get() = remarques.any { !it.prise }

    /** Vrai tant qu'aucun lien n'est posé : la tâche est « à relier ». */
    val aRelier: Boolean get() = liens.vide

    /** Ce que le passage a trouvé dans la boîte n'est plus valable : les liens ont changé, ou la boîte. */
    fun sansMails(): Suivi = copy(mails = emptyList(), jointes = 0, autres = emptyList(), mots = emptyList(), cherche = 0, dernierMail = 0)

    internal fun versJson(): JSONObject = JSONObject()
        .put("liens", liens.versJson()).put("ecartes", JSONArray(ecartes.sorted())).putOpt("dossier", dossier)
        .put("mails", JSONArray(mails)).put("jointes", jointes)
        .put("autres", JSONArray(autres.map { JSONObject().put("nom", it.qui.nom).put("adresse", it.qui.adresse).put("mails", it.mails).put("dernier", it.dernier) }))
        .put("mots", JSONArray(mots.map { JSONObject().put("mot", it.mot).put("mails", it.mails) }))
        .put("fichiers", JSONArray(fichiers.map { JSONObject().put("nom", it.nom).put("taille", it.taille).put("modifie", it.modifie).put("type", it.type) }))
        .put("cherche", cherche).put("dernierMail", dernierMail)
        .putOpt("avis", avis?.versJson()).put("empreinte", empreinte).put("anciennes", JSONArray(anciennes.map { it.versJson() }))
        .put("lisTout", lisTout).put("touche", touche).putOpt("recherche", recherche?.versJson())
        .put("remarques", JSONArray(remarques.map { JSONObject().put("id", it.id).put("texte", it.texte).put("quand", it.quand).put("prise", it.prise) }))
        .put("echec", echec).put("echecLe", echecLe)

    internal companion object {
        fun depuisJson(cle: String, o: JSONObject): Suivi? = try {
            fun objets(nom: String) = o.optJSONArray(nom)?.let { a -> List(a.length()) { a.getJSONObject(it) } }.orEmpty()
            fun textes(nom: String) = o.optJSONArray(nom)?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()
            Suivi(
                cle = cle, liens = Liens.depuisJson(o.optJSONObject("liens")), ecartes = textes("ecartes").toSet(),
                dossier = o.optString("dossier").takeIf { it.isNotEmpty() },
                mails = textes("mails"), jointes = o.optInt("jointes"),
                autres = objets("autres").map { Trouve(Correspondant(it.getString("nom"), it.getString("adresse")), it.getInt("mails"), it.getLong("dernier")) },
                mots = objets("mots").map { MotCompte(it.getString("mot"), it.getInt("mails")) },
                fichiers = objets("fichiers").map { Fichier(it.getString("nom"), it.getLong("taille"), it.getLong("modifie"), it.getString("type")) },
                cherche = o.optLong("cherche"), dernierMail = o.optLong("dernierMail"),
                avis = Avis.depuisJson(o.optJSONObject("avis")), empreinte = o.optString("empreinte"),
                anciennes = objets("anciennes").map(Question::depuisJson), lisTout = o.optBoolean("lisTout"), touche = o.optBoolean("touche"),
                recherche = Trouvaille.depuisJson(o.optJSONObject("recherche")),
                remarques = objets("remarques").map { Remarque(it.getString("id"), it.getString("texte"), it.getLong("quand"), it.optBoolean("prise")) },
                echec = o.optString("echec"), echecLe = o.optLong("echecLe"),
            )
        } catch (_: JSONException) {
            null
        }
    }
}

/**
 * Les suivis et les mails liés gardés sur le téléphone. Leur contenu est chiffré comme celui des
 * tâches. Un suivi ne se change que par [changer] : le passage et les gestes de l'utilisateur
 * écrivent chacun de leur côté, et aucun ne doit effacer ce que l'autre vient de poser.
 */
class Suivis(private val base: AccesSuivis, coffre: CoffreFort) {
    private val cle = CleDesContenus(coffre)

    fun tous(): Map<String, Suivi> = base.suivis().mapNotNull(::ouvrir).associateBy { it.cle }

    /** Le suivi d'une tâche ; vide si elle n'en a pas encore, ou s'il ne se déchiffre plus. */
    fun lire(tache: String): Suivi = base.suivi(tache)?.let(::ouvrir) ?: Suivi(tache)

    /** Change le suivi d'une tâche d'un seul coup. Rend le nouveau, ou null si le téléphone n'a pas pu le garder. */
    fun changer(tache: String, changement: (Suivi) -> Suivi): Suivi? = synchronized(verrou) {
        val nouveau = changement(lire(tache)).copy(cle = tache)
        val ligne = Chiffre.fermer(cle::lire, "suivi-$tache", nouveau.versJson().toString()) ?: return null
        base.ecrire(LigneSuivi(tache, ligne))
        nouveau
    }

    /** Les mails gardés parmi [cles], dans cet ordre. */
    fun mails(cles: List<String>): List<Mail> {
        val lus = cles.chunked(LOT).flatMap { base.mails(it) }.mapNotNull { ligne -> ouvrirMail(ligne)?.let { ligne.cle to it } }.toMap()
        return cles.mapNotNull { lus[it] }
    }

    /** Faux si le téléphone n'a pas pu chiffrer : rien n'est alors gardé. */
    fun garder(mails: List<Mail>): Boolean {
        val lignes = mails.mapNotNull { m -> Chiffre.fermer(cle::lire, "mail-${m.cle}", m.versJson().toString())?.let { LigneMail(m.cle, it) } }
        return (lignes.size == mails.size).also { if (it && lignes.isNotEmpty()) base.garder(lignes) }
    }

    /** Retire du téléphone les mails gardés qu'aucune tâche ne cite plus. La boîte, elle, n'est jamais touchée. */
    fun nettoyer() = synchronized(verrou) {
        val utiles = tous().values.flatMap { it.mails }.toSet()
        base.clesDesMails().filterNot { it in utiles }.chunked(LOT).forEach(base::oublier)
    }

    /** La boîte mail a été oubliée ou changée : plus rien de ce qui en venait n'est gardé. Les liens restent. */
    fun oublierLaBoite() = synchronized(verrou) {
        base.oublierLesMails()
        tous().values.forEach { suivi -> changer(suivi.cle) { it.sansMails() } }
    }

    /** Le compte Nextcloud a été oublié : la liste des fichiers n'est plus la bonne. Les liens restent. */
    fun oublierLesFichiers() = synchronized(verrou) {
        tous().values.forEach { suivi -> changer(suivi.cle) { it.copy(fichiers = emptyList(), dossier = null) } }
    }

    private fun ouvrir(ligne: LigneSuivi): Suivi? = try {
        Chiffre.ouvrir(cle::lire, "suivi-${ligne.cle}", ligne.contenu)?.let { Suivi.depuisJson(ligne.cle, JSONObject(it)) }
    } catch (_: JSONException) {
        null
    }

    private fun ouvrirMail(ligne: LigneMail): Mail? = try {
        Chiffre.ouvrir(cle::lire, "mail-${ligne.cle}", ligne.contenu)?.let { Mail.depuisJson(JSONObject(it)) }
    } catch (_: JSONException) {
        null
    }

    companion object {
        private val verrou = Any()
        private const val LOT = 200

        @Volatile private var unique: Suivis? = null

        /** Les suivis de l'app, ouverts une seule fois. */
        fun duTelephone(contexte: Context): Suivis = unique ?: synchronized(verrou) {
            unique ?: Suivis(Base.ouvrir(contexte).suivis(), CoffreFort(contexte.applicationContext)).also { unique = it }
        }
    }
}
