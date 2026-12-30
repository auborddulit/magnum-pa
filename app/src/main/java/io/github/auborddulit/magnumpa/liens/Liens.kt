package io.github.auborddulit.magnumpa.liens

import io.github.auborddulit.magnumpa.mail.Correspondant
import io.github.auborddulit.magnumpa.mail.Domaines
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.mail.TexteDuMail
import io.github.auborddulit.magnumpa.mail.Trouve
import java.text.Normalizer
import org.json.JSONArray
import org.json.JSONObject

/** Ce qui rattache une tâche à des mails : une adresse exacte, toute une entreprise, ou un mot. */
sealed interface Lien {
    val texte: String

    data class Contact(override val texte: String) : Lien
    /** Un nom de domaine : « exemple.fr ». Jamais un domaine partagé par tout le monde (gmail.com, orange.fr…). */
    data class Domaine(override val texte: String) : Lien
    data class Mot(override val texte: String) : Lien

    companion object {
        const val MOT_MIN = 3
        const val MOT_MAX = 60

        /**
         * Ce que l'utilisateur a écrit, compris comme un lien : « paul@exemple.fr » est un contact,
         * « exemple.fr » ou « @exemple.fr » une entreprise, le reste un mot. Null si rien n'en sort.
         */
        fun lire(saisie: String): Lien? {
            val texte = TexteDuMail.nettoyer(saisie)
            Domaines.normaliser(texte)?.let { net ->
                return when {
                    '@' in net -> Contact(net)
                    // Un domaine partagé ramènerait les mails de parfaits inconnus.
                    Domaines.partage(net) -> null
                    else -> Domaine(net)
                }
            }
            return texte.takeIf { it.length in MOT_MIN..MOT_MAX && '@' !in it }?.let { Mot(it.lowercase()) }
        }
    }
}

/** Les liens d'une tâche. Un seul suffit, quel qu'il soit. */
data class Liens(val contacts: Set<String> = emptySet(), val domaines: Set<String> = emptySet(), val mots: Set<String> = emptySet()) {
    /** Jamais une adresse ni un mot de l'utilisateur dans un message technique ou un journal. */
    override fun toString() = "Liens(…)"

    val vide: Boolean get() = contacts.isEmpty() && domaines.isEmpty() && mots.isEmpty()

    /** Vrai s'il y a un contact ou une entreprise : c'est alors d'eux que viennent les mails liés. */
    val aQuelquUn: Boolean get() = contacts.isNotEmpty() || domaines.isNotEmpty()

    /** Dans l'ordre d'affichage : les personnes, les entreprises, puis les mots. */
    val tous: List<Lien> get() = contacts.sorted().map(Lien::Contact) + domaines.sorted().map(Lien::Domaine) + mots.sorted().map(Lien::Mot)

    operator fun plus(lien: Lien): Liens = when (lien) {
        is Lien.Contact -> copy(contacts = contacts + lien.texte)
        is Lien.Domaine -> copy(domaines = domaines + lien.texte)
        is Lien.Mot -> copy(mots = mots + lien.texte)
    }

    operator fun minus(lien: Lien): Liens = when (lien) {
        is Lien.Contact -> copy(contacts = contacts - lien.texte)
        is Lien.Domaine -> copy(domaines = domaines - lien.texte)
        is Lien.Mot -> copy(mots = mots - lien.texte)
    }

    operator fun contains(lien: Lien): Boolean = lien in tous

    /** Vrai si [adresse] est un contact rattaché, ou écrit depuis une entreprise rattachée. */
    fun concerne(adresse: String): Boolean {
        val nette = adresse.lowercase()
        val domaine = nette.substringAfterLast('@', "")
        return nette in contacts || domaines.any { domaine == it || domaine.endsWith(".$it") }
    }

    /** Vrai si [mail] vient d'un contact ou d'une entreprise rattachés, ou s'il leur est adressé (dossier des envoyés). */
    fun concerne(mail: Mail): Boolean = mail.autres.any { concerne(it.adresse) }

    fun versJson(): JSONObject =
        JSONObject().put("contacts", JSONArray(contacts.sorted())).put("domaines", JSONArray(domaines.sorted())).put("mots", JSONArray(mots.sorted()))

    companion object {
        fun depuisJson(o: JSONObject?): Liens {
            fun lus(nom: String) = o?.optJSONArray(nom)?.let { a -> List(a.length()) { a.optString(it) }.filter(String::isNotEmpty).toSet() }.orEmpty()
            return Liens(lus("contacts"), lus("domaines"), lus("mots"))
        }
    }
}

/** Une suite de mails qui se répondent. Les plus anciens d'abord, comme on les lit. */
data class Conversation(val mails: List<Mail>) {
    override fun toString() = "Conversation(…)"

    /** La désigne dans l'app : la clé de son premier mail. */
    val cle: String get() = mails.first().cle
    val dernier: Mail get() = mails.last()
    /** L'objet du premier mail, sans les « Re: » accumulés. */
    val objet: String get() = sansReponse(mails.first().objet)

    /** Tous les identifiants de la conversation : une réponse future qui en cite un en fait partie. */
    val identifiants: Set<String> get() = mails.flatMap { it.cites + it.identifiant }.filter(String::isNotEmpty).toSet()

    companion object {
        private val REPONSE = Regex("""^\s*((re|tr|fwd?|rép|réf|aw)\s*:\s*)+""", RegexOption.IGNORE_CASE)
        fun sansReponse(objet: String): String = objet.replace(REPONSE, "").trim()
    }
}

/** Les règles qui relient des mails à une tâche. Rien ici ne touche au réseau. */
object Regles {
    /** Regroupe des mails par conversation (Message-ID, In-Reply-To, References). La plus récemment active d'abord. */
    fun conversations(mails: List<Mail>): List<Conversation> {
        val chef = HashMap<String, String>()
        fun racine(x: String): String {
            var r = x
            while (true) r = chef[r]?.takeIf { it != r } ?: break
            return r
        }
        fun unir(a: String, b: String) { chef[racine(a)] = racine(b) }
        for (mail in mails) {
            // Un mail sans identifiant reste seul : rien ne permet de dire à quoi il répond.
            val ids = (mail.cites + mail.identifiant).filter(String::isNotEmpty).ifEmpty { listOf("seul:${mail.cle}") }
            ids.forEach { chef.putIfAbsent(it, it) }
            ids.drop(1).forEach { unir(it, ids.first()) }
            chef["mail:${mail.cle}"] = racine(ids.first())
        }
        return mails.groupBy { racine("mail:${it.cle}") }.values
            .map { groupe -> Conversation(groupe.sortedWith(compareBy<Mail> { it.date }.thenBy { it.cle })) }
            .sortedWith(compareByDescending<Conversation> { it.dernier.date }.thenBy { it.cle })
    }

    /** Vrai si [mail] appartient à une conversation écartée : lui, ou un mail auquel il répond. */
    fun ecarte(mail: Mail, ecartes: Set<String>): Boolean =
        ecartes.isNotEmpty() && (mail.identifiant in ecartes || mail.cle in ecartes || mail.cites.any { it in ecartes })

    /**
     * Ceux qui apparaissent dans [mails] sans être rattachés à la tâche, ni être l'utilisateur lui-même :
     * combien de mails, et quand le dernier. Les plus récents d'abord.
     */
    fun aRattacher(mails: List<Mail>, liens: Liens, moi: String): List<Trouve> =
        mails.flatMap { mail -> mail.autres.map { it to mail } }
            .filter { (qui, _) -> qui.adresse.isNotEmpty() && !qui.adresse.equals(moi, ignoreCase = true) && !liens.concerne(qui.adresse) }
            .groupBy { (qui, _) -> qui.adresse }
            .map { (_, paires) ->
                val recent = paires.maxBy { it.second.date }
                Trouve(recent.first, paires.map { it.second.cle }.distinct().size, recent.second.date)
            }
            .sortedWith(compareByDescending<Trouve> { it.dernier }.thenBy { it.qui.adresse })

    /**
     * Les mots du titre d'une tâche qui valent la peine d'être cherchés dans la boîte : assez longs,
     * et pas de ceux qu'on trouve dans tous les mails. Trois au plus, les plus longs d'abord.
     */
    fun motsDuTitre(titre: String): List<String> =
        MOT.findAll(titre.lowercase()).map { it.value }
            .filter { it.length >= 4 && sansAccents(it) !in BANALS && !it.all(Char::isDigit) }
            .distinct().sortedByDescending { it.length }.take(3).toList()

    internal fun sansAccents(mot: String): String = Normalizer.normalize(mot, Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }

    private val MOT = Regex("""[\p{L}\p{N}]+""")

    /** Des mots trop courants pour retrouver quoi que ce soit, en français et en anglais. */
    private val BANALS = setOf(
        "avec", "sans", "pour", "dans", "chez", "vers", "entre", "depuis", "avant", "apres", "pendant", "comme", "aussi",
        "nous", "vous", "elle", "elles", "leur", "leurs", "notre", "votre", "cette", "cela", "celui", "celle", "tout", "tous", "toute", "toutes",
        "faire", "refaire", "voir", "revoir", "envoyer", "renvoyer", "demander", "appeler", "rappeler", "relancer", "payer", "regler", "trouver",
        "chercher", "repondre", "ecrire", "prendre", "donner", "signer", "remplir", "verifier", "preparer", "mettre", "finir", "terminer",
        "changer", "renouveler", "resilier", "commander", "acheter", "vendre", "declarer", "contacter", "reprendre", "obtenir", "recevoir",
        "transmettre", "valider", "choisir", "comparer", "negocier", "annuler", "modifier", "reserver", "organiser", "prevoir", "planifier",
        "nouveau", "nouvelle", "ancien", "ancienne", "prochain", "prochaine", "dernier", "derniere", "urgent", "urgente",
        "mail", "mails", "courrier", "courriers", "dossier", "dossiers", "document", "documents", "papier", "papiers", "tache", "taches",
        "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche", "janvier", "fevrier", "mars", "avril", "juin", "juillet",
        "aout", "septembre", "octobre", "novembre", "decembre", "semaine", "mois", "annee", "demain",
        "with", "from", "this", "that", "about", "send", "call", "find", "check", "make", "next", "last", "week", "month", "year", "todo",
    )
}
