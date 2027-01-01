package io.github.auborddulit.magnumpa.mail

import io.github.auborddulit.magnumpa.liens.Liens
import io.github.auborddulit.magnumpa.liens.Regles
import jakarta.mail.AuthenticationFailedException
import jakarta.mail.FetchProfile
import jakarta.mail.Flags
import jakarta.mail.Folder
import jakarta.mail.FolderClosedException
import jakarta.mail.Message
import jakarta.mail.MessageRemovedException
import jakarta.mail.MessagingException
import jakarta.mail.Session
import jakarta.mail.Store
import jakarta.mail.StoreClosedException
import jakarta.mail.UIDFolder
import jakarta.mail.internet.MailDateFormat
import jakarta.mail.search.AndTerm
import jakarta.mail.search.BodyTerm
import jakarta.mail.search.ComparisonTerm
import jakarta.mail.search.HeaderTerm
import jakarta.mail.search.OrTerm
import jakarta.mail.search.ReceivedDateTerm
import jakarta.mail.search.SearchTerm
import jakarta.mail.search.SubjectTerm
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import java.text.ParseException
import java.util.Date
import java.util.Properties
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocketFactory
import org.eclipse.angus.mail.imap.IMAPFolder
import org.eclipse.angus.mail.imap.IMAPStore
import org.eclipse.angus.mail.imap.protocol.IMAPProtocol
import org.eclipse.angus.mail.imap.protocol.MessageSet
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Pourquoi la boîte mail n'a pas pu être lue. Chaque cas a son message à l'écran. */
enum class PanneMail {
    /** La boîte s'ouvre, mais elle refuse de chercher : ce n'est pas la même chose que « aucun mail ». */
    RECHERCHE_REFUSEE,
    IDENTIFIANTS_REFUSES, SERVEUR_INTROUVABLE, SERVEUR_MUET, CERTIFICAT_REFUSE, CHIFFREMENT_IMPOSSIBLE,
    /** Le téléphone n'a pas pu garder ce qui a été lu. */
    STOCKAGE,
    AUTRE,
}

/** Ce qu'une lecture de la boîte a donné, ou la raison de l'échec. */
sealed interface Releve<out T> {
    data class Reussi<T>(val valeur: T) : Releve<T>
    data class Rate(val panne: PanneMail) : Releve<Nothing>
}

/** Le serveur a répondu « non » à une recherche, sans couper la liaison. Les recherches suivantes restent possibles. */
class RechercheRefusee internal constructor(cause: Exception) : MessagingException("recherche refusée", cause)

/** Les dossiers de la boîte : celui des envoyés, s'il a été trouvé, et tous ceux où le chercher. */
data class Dossiers(val envoyes: String?, val autres: List<String>, val brouillons: String? = null, val vue: Vue? = null)

/**
 * Ce que la boîte montre à l'app : combien de [mails] sur les [jours] derniers jours, dans quels
 * [dossiers], et la date du [dernier] reçu (0 s'il n'y en a pas). Aucun contenu.
 */
data class Vue(val mails: Int, val jours: Int, val dossiers: List<String>, val dernier: Long, val quand: Long) {
    fun versTexte(): String = JSONObject().put("mails", mails).put("jours", jours).put("dossiers", JSONArray(dossiers)).put("dernier", dernier).put("quand", quand).toString()

    companion object {
        fun depuisTexte(texte: String?): Vue? = try {
            texte?.let(::JSONObject)?.let { o ->
                Vue(o.getInt("mails"), o.getInt("jours"), o.getJSONArray("dossiers").let { a -> List(a.length()) { a.getString(it) } }, o.getLong("dernier"), o.getLong("quand"))
            }
        } catch (_: JSONException) {
            null
        }
    }
}

/**
 * La connexion à la boîte mail : IMAP, toujours chiffrée avant l'envoi du mot de passe, certificat
 * vérifié (règle 9). Il n'existe aucun chemin sans chiffrement, et aucun code d'envoi de mail dans
 * l'app (règle 1). Les dossiers ne sont ouverts qu'en lecture seule : rien n'est déplacé, supprimé
 * ni marqué comme lu (règle 2). Une seule écriture existe : ajouter un brouillon dans le dossier des
 * brouillons, à la demande de l'utilisateur ([BoiteOuverte.deposer]). Repris de John McClean.
 *
 * Les deux paramètres ne servent qu'aux essais ; l'app garde les vérifications du téléphone.
 */
class ConnexionImap(
    private val fabrique: SSLSocketFactory? = null,
    private val verificateurDeNom: HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier(),
) {
    /**
     * Se connecte, ouvre la boîte de réception en lecture seule, y fait une vraie recherche et trouve le
     * dossier des envoyés. Ne modifie rien. Sans la recherche, « Connexion réussie » en dirait trop :
     * elle compte aussi les mails des [jours] derniers jours, dossier par dossier, pour montrer ce qui est vu.
     */
    fun tester(compte: CompteMail, envoyes: String? = null, jours: Int = JOURS): Releve<Dossiers> = ouvrir(compte, envoyes) { boite ->
        boite.essayerUneRecherche()
        Dossiers(boite.envoyes, boite.autres, boite.brouillons, boite.regarder(jours))
    }

    /** Une visite de la boîte : [travail] y lit ce qu'il veut, puis tout est refermé. [envoyes] : le dossier choisi à la main, s'il y en a un. */
    fun <T> ouvrir(compte: CompteMail, envoyes: String?, travail: (BoiteOuverte) -> T): Releve<T> {
        var nomRefuse = false
        var chiffree = false
        // Appelé dès que la liaison est chiffrée, et avant l'envoi du mot de passe.
        val verificateur = HostnameVerifier { nom, session ->
            chiffree = true
            verificateurDeNom.verify(nom, session).also { if (!it) nomRefuse = true }
        }
        return try {
            Session.getInstance(proprietes(compte.securite, verificateur)).getStore(protocole(compte.securite)).use { boite ->
                boite.connect(compte.serveur, compte.port, compte.identifiant, compte.motDePasse)
                val ouverte = BoiteOuverte(boite, compte.adresse, envoyes)
                try { Releve.Reussi(travail(ouverte)) } finally { ouverte.fermer() }
            }
        } catch (e: MessagingException) {
            val raison = if (nomRefuse) PanneMail.CERTIFICAT_REFUSE else traduire(e)
            // Un serveur qui refuse de chiffrer répond comme pour un mauvais mot de passe, qui n'est pourtant pas parti.
            val sansChiffrement = compte.securite == Securite.STARTTLS && !chiffree &&
                (raison == PanneMail.IDENTIFIANTS_REFUSES || raison == PanneMail.AUTRE)
            Releve.Rate(
                when {
                    sansChiffrement -> PanneMail.CHIFFREMENT_IMPOSSIBLE
                    // Le chiffrement avait réussi : c'est une coupure, survenue ensuite.
                    chiffree && raison == PanneMail.CHIFFREMENT_IMPOSSIBLE -> PanneMail.SERVEUR_MUET
                    else -> raison
                },
            )
        } catch (_: RuntimeException) {
            // Une réponse du serveur que la bibliothèque ne sait pas lire ne doit pas fermer l'app.
            Releve.Rate(PanneMail.AUTRE)
        }
    }

    private fun protocole(securite: Securite) = if (securite == Securite.TLS) "imaps" else "imap"

    private fun proprietes(securite: Securite, verificateur: HostnameVerifier) = Properties().apply {
        val p = "mail.${protocole(securite)}"
        if (securite == Securite.STARTTLS) {
            put("$p.starttls.enable", "true")
            // Sans chiffrement possible, on abandonne avant d'envoyer le mot de passe.
            put("$p.starttls.required", "true")
        }
        put("$p.ssl.checkserveridentity", "true")
        // Angus Mail demande la vérification du nom du serveur sous la forme « LDAPS », qu'Android
        // ne fait pas. Sans cette ligne, un certificat valable d'un AUTRE serveur serait accepté.
        // Elle s'applique avant l'envoi du mot de passe.
        put("$p.ssl.hostnameverifier", verificateur)
        put("$p.ssl.protocols", "TLSv1.2 TLSv1.3")
        fabrique?.let { put("$p.ssl.socketFactory", it) }
        put("$p.peek", "true") // lire sans marquer comme lu
        put("$p.fetchsize", "65536")
        put("mail.mime.allowutf8", "true")
        put("$p.connectiontimeout", DELAI_MS)
        // Chercher un mot dans le texte de trois mois de mails peut prendre du temps au serveur.
        put("$p.timeout", DELAI_LECTURE_MS)
        put("$p.writetimeout", DELAI_MS)
    }

    private fun traduire(e: MessagingException): PanneMail {
        val causes = causes(e)
        return when {
            causes.any { it is RechercheRefusee } -> PanneMail.RECHERCHE_REFUSEE
            causes.any { it is AuthenticationFailedException } -> PanneMail.IDENTIFIANTS_REFUSES
            causes.any { it is UnknownHostException } -> PanneMail.SERVEUR_INTROUVABLE
            causes.any { it is CertificateException } -> PanneMail.CERTIFICAT_REFUSE
            causes.any { it is SocketTimeoutException || it is ConnectException || it is NoRouteToHostException ||
                it is FolderClosedException || it is StoreClosedException } ->
                PanneMail.SERVEUR_MUET
            causes.any { it is SSLException } -> PanneMail.CHIFFREMENT_IMPOSSIBLE
            else -> PanneMail.AUTRE
        }
    }

    /** Toutes les causes d'une erreur : Angus Mail en range une partie dans « nextException ». */
    private fun causes(e: Throwable): Set<Throwable> {
        val vues = linkedSetOf<Throwable>()
        val file = ArrayDeque(listOf(e))
        while (file.isNotEmpty()) {
            val x = file.removeFirst()
            if (!vues.add(x)) continue
            x.cause?.let(file::add)
            (x as? MessagingException)?.nextException?.let(file::add)
        }
        return vues
    }

    private companion object {
        const val DELAI_MS = "15000"
        const val DELAI_LECTURE_MS = "60000"
        /** La période regardée par l'essai, si l'utilisateur n'en a pas choisi une autre. */
        const val JOURS = 90
    }
}

/**
 * La boîte, le temps d'une visite. Les dossiers ne sont ouverts qu'en lecture seule, et refermés sans
 * rien effacer. Le dépôt d'un brouillon n'ouvre aucun dossier.
 *
 * On cherche dans la réception, les envoyés et tous les autres dossiers (archives, classement de
 * l'utilisateur), sauf la corbeille, les indésirables et les brouillons. Chaque dossier ouvert occupe
 * une liaison, et une boîte n'en accepte qu'une dizaine : la réception et les envoyés restent ouverts,
 * les autres le sont l'un après l'autre.
 */
class BoiteOuverte internal constructor(private val boite: Store, private val moi: String, private val choisi: String?) {
    private val ouverts = mutableMapOf<String, Folder>()
    /** Le seul autre dossier ouvert en ce moment, s'il y en a un. */
    private var aCote: Folder? = null
    /** Dans chaque dossier, les numéros des mails de la période : du premier au dernier, ou null s'il n'y en a pas. */
    private val plages = mutableMapOf<Pair<String, Long>, IntRange?>()

    /** Un endroit où chercher. [sens] : de quel côté y est l'utilisateur. */
    private class Lieu(val nom: String, val sens: Sens)
    private enum class Sens { RECU, ENVOYE, MELE }

    /** Les dossiers de la boîte, hors réception : c'est parmi eux que se trouve celui des envoyés. */
    val autres: List<String> by lazy { dossiers.map { it.fullName }.filterNot { it.equals(RECEPTION, ignoreCase = true) } }

    /** Le dossier des envoyés : celui choisi à la main s'il existe encore, sinon par son rôle, sinon par un nom habituel. */
    val envoyes: String? by lazy {
        (dossiers.firstOrNull { it.fullName == choisi }
            ?: dossiers.firstOrNull { d -> (d as? IMAPFolder)?.attributes.orEmpty().any { it.equals("\\Sent", ignoreCase = true) } }
            ?: dossiers.firstOrNull { it.name.lowercase() in NOMS_ENVOYES })?.fullName
    }

    /** Le dossier des brouillons, d'après son rôle déclaré par le serveur. Null si le serveur n'en déclare pas. */
    val brouillons: String? by lazy { Lettre.dossier(dossiers.map { it.fullName to (it as? IMAPFolder)?.attributes.orEmpty().toList() }, null) }

    /**
     * La seule écriture de l'app dans la boîte : ajouter un brouillon dans le dossier des brouillons
     * ([choisi] à la main, sinon trouvé par son rôle). Rien n'est envoyé, remplacé ni supprimé, et
     * aucun dossier n'est ouvert en écriture : le message est seulement ajouté.
     */
    fun deposer(lettre: Lettre, choisi: String?): Depose {
        val nom = Lettre.dossier(dossiers.map { it.fullName to (it as? IMAPFolder)?.attributes.orEmpty().toList() }, choisi) ?: return Depose.AChoisir(vus())
        boite.getFolder(nom).appendMessages(arrayOf(lettre.message()))
        return Depose.Fait(nom)
    }

    /** Les dossiers où l'on pourrait ranger les brouillons, avec leur nombre de messages : une simple lecture. */
    private fun vus(): List<DossierVu> = dossiers.filterNot { it.fullName.equals(RECEPTION, ignoreCase = true) }.take(DOSSIERS_MAX).map { dossier ->
        DossierVu(dossier.fullName, try { dossier.messageCount.takeIf { it >= 0 } } catch (e: MessagingException) { if (e is StoreClosedException) throw e else null })
    }

    private val dossiers: List<Folder> by lazy { boite.defaultFolder.list("*").filter { it.type and Folder.HOLDS_MESSAGES != 0 } }

    /** Gmail range tout mail, envoyé, reçu ou archivé, dans un seul dossier : ses autres dossiers n'en sont que des vues. */
    private val tout: String? by lazy {
        if ((boite as? IMAPStore)?.hasCapability("X-GM-EXT-1") != true) null
        else dossiers.firstOrNull { d -> d.roles().any { it == "\\all" } }?.fullName
    }

    /** Où chercher : la réception, les envoyés, puis les autres dossiers, sans ceux qu'il ne faut pas fouiller. */
    private val lieux: List<Lieu> by lazy {
        val exclus = dossiers.filter { d -> d.roles().any { it in ROLES_EXCLUS } }
        val autres = tout?.let(::listOf) ?: dossiers.filterNot { d ->
            d.fullName.equals(RECEPTION, ignoreCase = true) || d.fullName == envoyes ||
                exclus.any { d.fullName == it.fullName || d.fullName.startsWith(it.fullName + it.separator) } ||
                d.fullName.split(d.separator).any { Regles.sansAccents(it.lowercase()) in NOMS_EXCLUS }
        }.map { it.fullName }
        listOf(Lieu(RECEPTION, Sens.RECU)) + listOfNotNull(envoyes?.let { Lieu(it, Sens.ENVOYE) }) + autres.map { Lieu(it, Sens.MELE) }
    }

    /** Pour compter sans compter deux fois : si un dossier contient tout, lui seul. */
    private val lieuxSansDoublon: List<Lieu> get() = tout?.let { nom -> lieux.filter { it.nom == nom } } ?: lieux

    private fun Folder.roles(): List<String> = (this as? IMAPFolder)?.attributes.orEmpty().map { it.lowercase() }

    internal fun reception(): Folder = dossier(RECEPTION)

    /** Une vraie recherche dans la réception, courte : la boîte la comprend-elle ? */
    internal fun essayerUneRecherche() {
        numeros(reception(), System.currentTimeMillis() - ESSAI_MS, SubjectTerm("a"))
    }

    /** Compte les mails de la période, dossier par dossier. Un dossier qui refuse n'est ni compté ni cité. */
    internal fun regarder(jours: Int): Vue {
        val maintenant = System.currentTimeMillis()
        val vus = mutableListOf<String>()
        var dernier = 0L
        val mails = parcourir(lieuxSansDoublon, maintenant - jours * JOUR_MS) { dossier, sens ->
            val numeros = numeros(dossier, maintenant - jours * JOUR_MS)
            vus += dossier.fullName
            if (sens != Sens.ENVOYE) numeros.lastOrNull()?.let { n -> dernier = maxOf(dernier, dossier.siLisible(null) { dossier.getMessage(n).receivedDate }?.time ?: 0L) }
            numeros
        }.size
        return Vue(mails, jours, vus, dernier, maintenant)
    }

    /** Le dossier des envoyés, ou null s'il n'y en a pas ou s'il ne s'ouvre pas : la réception se lit quand même. */
    private fun dossierEnvoyes(): Folder? {
        val nom = envoyes ?: return null
        return try {
            dossier(nom)
        } catch (e: MessagingException) {
            if (e is FolderClosedException || e is StoreClosedException) throw e
            null
        }
    }

    private fun dossier(nom: String): Folder = ouverts.getOrPut(nom) { boite.getFolder(nom).also { it.open(Folder.READ_ONLY) } }

    /** Un dossier autre que la réception et les envoyés : l'ouvrir referme le précédent. */
    private fun autre(nom: String): Folder {
        aCote?.let { if (it.fullName == nom && it.isOpen) return it else refermer(it) }
        aCote = null
        return boite.getFolder(nom).also { it.open(Folder.READ_ONLY); aCote = it }
    }

    /**
     * Fait [lecture] dans chaque dossier de [ou], l'un après l'autre. Un dossier de classement qui ne
     * s'ouvre pas ou refuse la recherche est sauté ; pour la réception et les envoyés, un refus se dit.
     */
    private fun <T> parcourir(ou: List<Lieu>, depuis: Long, lecture: (Folder, Sens) -> List<T>): List<T> = ou.flatMap { lieu ->
        when (lieu.sens) {
            Sens.RECU -> lecture(reception(), lieu.sens)
            Sens.ENVOYE -> dossierEnvoyes()?.let { lecture(it, lieu.sens) }.orEmpty()
            Sens.MELE -> {
                val cle = lieu.nom to depuis
                // Déjà vu pendant cette visite : rien n'y date de la période, inutile de le rouvrir.
                if (cle in plages && plages[cle] == null) return@flatMap emptyList()
                try {
                    lecture(autre(lieu.nom), lieu.sens)
                } catch (e: MessagingException) {
                    if (e is FolderClosedException || e is StoreClosedException || (e !is RechercheRefusee && aCote?.isOpen == false)) throw e
                    emptyList()
                }
            }
        }
    }

    private fun refermer(dossier: Folder) {
        // « false » : ne jamais effacer définitivement en refermant (règle 2).
        try { if (dossier.isOpen) dossier.close(false) } catch (_: MessagingException) { } catch (_: RuntimeException) { }
    }

    internal fun fermer() {
        (ouverts.values + listOfNotNull(aCote)).forEach(::refermer)
        ouverts.clear()
        aCote = null
    }

    /** Combien de mails parlent de [mot], dans l'objet ou dans le texte, depuis [depuis]. */
    fun compter(mot: String, depuis: Long): Int = 
        parcourir(lieuxSansDoublon, depuis) { dossier, _ -> numeros(dossier, depuis, mots(listOf(mot))) }.size

    /** Combien de mails viennent de [qui] (une adresse ou un nom de domaine), ou lui sont adressés, depuis [depuis]. */
    fun compterDe(qui: String, depuis: Long): Int = 
        parcourir(lieuxSansDoublon, depuis) { dossier, sens -> numeros(dossier, depuis, gens(listOf(qui), sens)) }.size

    /**
     * Les mails liés par [liens], les plus récents d'abord, [combien] au plus, avec leurs seuls en-têtes.
     * Avec un contact ou une entreprise, le mail doit venir d'eux ou leur être adressé, ce qui est
     * revérifié ici sur l'adresse exacte ; s'il y a aussi des mots, il en faut un. Avec des mots
     * seuls, il suffit qu'il en contienne un.
     */
    fun chercher(liens: Liens, depuis: Long, combien: Int): List<Mail> {
        if (liens.vide) return emptyList()
        val qui = (liens.contacts + liens.domaines).filter(::cherchable)
        if (liens.aQuelquUn && qui.isEmpty()) return emptyList()
        val quoi = liens.mots.toList()
        return parcourir(lieux, depuis) { dossier, sens ->
            val numeros = numeros(dossier, depuis, if (qui.isEmpty()) null else gens(qui, sens), if (quoi.isEmpty()) null else mots(quoi))
            enTetes(dossier, sens, numeros.takeLast(combien + MARGE))
        }.filter { !liens.aQuelquUn || liens.concerne(it) }.distinctBy { it.cle }.sortedByDescending { it.date }.take(combien)
    }

    /** Le texte et la liste des pièces jointes de [mail], ou [mail] tel quel s'il n'est plus dans la boîte. */
    fun completer(mail: Mail): Mail {
        val (dossier, message) = retrouver(mail) ?: return mail
        return mail.copy(
            texte = dossier.siLisible("") { TexteDuMail.texte(message, TEXTE_MAX) },
            pieces = dossier.siLisible(emptyList()) { TexteDuMail.pieces(message) },
        )
    }

    /** Les octets d'une pièce jointe. Null si elle a disparu, ou si elle pèse plus de [max] octets. */
    fun piece(mail: Mail, piece: Piece, max: Int): ByteArray? {
        val (dossier, message) = retrouver(mail) ?: return null
        return dossier.siLisible(null) { TexteDuMail.partie(message, piece.chemin)?.let { TexteDuMail.octets(it, max) } }
    }

    /**
     * Ceux dont le nom ou l'adresse contient [texte], parmi les expéditeurs et les destinataires
     * depuis [depuis]. Les plus récents d'abord, [combien] au plus. L'utilisateur lui-même n'y est pas.
     */
    fun correspondants(texte: String, depuis: Long, combien: Int = 6): List<Trouve> {
        if (!cherchable(texte)) return emptyList()
        val vus = parcourir(lieux, depuis) { dossier, sens ->
            enTetes(dossier, sens, numeros(dossier, depuis, gens(listOf(texte), sens)).takeLast(LOT))
        }.distinctBy { it.cle }
        return vus.flatMap { mail -> mail.autres.map { it to mail } }
            .filter { (qui, _) -> !qui.adresse.equals(moi, ignoreCase = true) && (qui.nom.contains(texte, ignoreCase = true) || qui.adresse.contains(texte, ignoreCase = true)) }
            .groupBy { it.first.adresse }
            .map { (_, paires) -> paires.maxBy { it.second.date }.let { Trouve(it.first, paires.size, it.second.date) } }
            .sortedWith(compareByDescending<Trouve> { it.dernier }.thenBy { it.qui.adresse }).take(combien)
    }

    private fun retrouver(mail: Mail): Pair<Folder, Message>? {
        val dossier = when {
            mail.dossier != null -> if (dossiers.any { it.fullName == mail.dossier }) autre(mail.dossier) else return null
            mail.envoye -> dossierEnvoyes() ?: return null
            else -> reception()
        }
        val uids = dossier as UIDFolder
        // Le serveur a renuméroté le dossier : ce numéro ne désigne plus ce mail.
        if (uids.uidValidity != mail.validite) return null
        val message = uids.getMessageByUID(mail.uid)?.takeUnless { it.isExpunged } ?: return null
        return dossier to message
    }

    /**
     * Les numéros des mails que le serveur trouve depuis [depuis]. La recherche lui est toujours
     * confiée : l'app ne télécharge jamais la boîte pour chercher elle-même. S'il la refuse,
     * [RechercheRefusee] le dit : un refus n'est pas « aucun mail ».
     *
     * Il cherche d'abord les mails de la période, une fois par dossier, puis seulement parmi eux :
     * fouiller le texte de toute une vieille boîte peut prendre plus longtemps que la liaison ne tient.
     */
    private fun numeros(dossier: Folder, depuis: Long, vararg termes: SearchTerm?): List<Int> {
        if (dossier.messageCount == 0) return emptyList()
        val periode = ReceivedDateTerm(ComparisonTerm.GE, Date(depuis))
        val plage = plages.getOrPut(dossier.fullName to depuis) {
            demander(dossier, null, periode).let { if (it.isEmpty()) null else it.first()..it.last() }
        } ?: return emptyList()
        return demander(dossier, plage, AndTerm((listOf<SearchTerm>(periode) + termes.filterNotNull()).toTypedArray()))
    }

    private fun demander(dossier: Folder, parmi: IntRange?, terme: SearchTerm): List<Int> = try {
        ((dossier as IMAPFolder).doCommand { protocole: IMAPProtocol ->
            if (parmi == null) protocole.search(terme) else protocole.search(arrayOf(MessageSet(parmi.first, parmi.last)), terme)
        } as IntArray).sorted()
    } catch (e: MessagingException) {
        if (e is FolderClosedException || e is StoreClosedException || !dossier.isOpen) throw e
        throw RechercheRefusee(e)
    }

    private fun enTetes(dossier: Folder, sens: Sens, numeros: List<Int>): List<Mail> {
        if (numeros.isEmpty()) return emptyList()
        val messages = dossier.getMessages(numeros.toIntArray()).filterNot { it.isExpunged }
        val aLire = FetchProfile().apply {
            // Les en-têtes eux-mêmes, et non leur résumé par le serveur (ENVELOPE) : un seul
            // expéditeur mal écrit y ferait échouer toute la lecture.
            EN_TETES.forEach(::add)
            add(IMAPFolder.FetchProfileItem.INTERNALDATE)
            add(FetchProfile.Item.FLAGS)
            add(UIDFolder.FetchProfileItem.UID)
        }
        dossier.fetch(messages.toTypedArray(), aLire)
        val validite = (dossier as UIDFolder).uidValidity
        return messages.mapNotNull { message ->
            // Un mail effacé entre-temps est sauté, comme ceux que l'utilisateur a supprimés sans vider la corbeille,
            // et comme un brouillon, où qu'il soit rangé : ce n'est pas un échange.
            try {
                if (message.isExpunged || message.isSet(Flags.Flag.DELETED) || message.isSet(Flags.Flag.DRAFT)) null else dossier.lire(message, sens, validite)
            } catch (_: MessageRemovedException) {
                null
            }
        }
    }

    private fun Folder.lire(message: Message, sens: Sens, validite: Long): Mail {
        fun un(nom: String): String? = siLisible(null) { message.getHeader(nom)?.firstOrNull() }
        fun tous(vararg noms: String): List<String> = noms.flatMap { nom -> siLisible(null) { message.getHeader(nom) }.orEmpty().toList() }
        val de = EnTetes.expediteur(un("From"))
        return Mail(
            envoye = sens == Sens.ENVOYE || (sens == Sens.MELE && de.adresse.equals(moi, ignoreCase = true)),
            dossier = if (sens == Sens.MELE) fullName else null,
            uid = (this as UIDFolder).getUID(message),
            validite = validite,
            identifiant = EnTetes.identifiant(un("Message-ID")),
            cites = EnTetes.identifiants(tous("In-Reply-To", "References")),
            de = de,
            pour = EnTetes.personnes(tous("To", "Cc", "Bcc")),
            objet = TexteDuMail.couper(EnTetes.texte(un("Subject")), 300),
            date = siLisible(null) { message.receivedDate }?.time
                ?: siLisible(null) { MailDateFormat().parse(un("Date").orEmpty()) }?.time ?: 0L,
        )
    }

    private fun ou(termes: List<SearchTerm>): SearchTerm = if (termes.size == 1) termes.single() else OrTerm(termes.toTypedArray())

    private fun mots(mots: List<String>): SearchTerm = ou(mots.flatMap { listOf(SubjectTerm(it), BodyTerm(it)) })

    /**
     * Dans la réception, ceux qui écrivent ; dans les envoyés, ceux à qui l'on écrit ; ailleurs, les
     * deux, et la suite revérifie le sens de chaque mail. La recherche
     * porte sur l'en-tête lui-même : tous les serveurs y cherchent un morceau de texte, là où
     * certains ne trouvent une adresse que si elle est complète.
     */
    private fun gens(qui: List<String>, sens: Sens): SearchTerm = ou(
        qui.flatMap { x ->
            when (sens) { Sens.RECU -> EXPEDITEUR; Sens.ENVOYE -> DESTINATAIRES; Sens.MELE -> EXPEDITEUR + DESTINATAIRES }.map { HeaderTerm(it, x) }
        },
    )

    /** Un texte hors de l'alphabet simple ferait refuser la recherche d'une personne par certains serveurs. */
    private fun cherchable(texte: String) = texte.isNotBlank() && texte.all { it in ' '..'~' }

    private companion object {
        const val RECEPTION = "INBOX"
        /** Ce qui est gardé du texte d'un mail, au plus. */
        const val TEXTE_MAX = 20_000
        /** Quelques mails de plus que demandé : la vérification de l'adresse exacte peut en écarter. */
        const val MARGE = 10
        const val LOT = 40
        const val DOSSIERS_MAX = 40
        const val JOUR_MS = 24 * 3600 * 1000L
        /** La période de la recherche d'essai : une semaine, pour une réponse rapide. */
        const val ESSAI_MS = 7 * JOUR_MS
        /** Les dossiers où l'on ne cherche jamais, par leur rôle, puis par leur nom, en minuscules et sans accents. */
        val ROLES_EXCLUS = setOf("\\trash", "\\junk", "\\drafts", "\\all", "\\flagged", "\\important")
        val NOMS_EXCLUS = setOf(
            "trash", "corbeille", "deleted", "deleted items", "deleted messages", "elements supprimes", "messages supprimes",
            "junk", "junk e-mail", "junk email", "junk mail", "spam", "bulk", "bulk mail", "pourriel", "pourriels",
            "indesirable", "indesirables", "courrier indesirable", "courriers indesirables", "messages indesirables",
            "draft", "drafts", "brouillon", "brouillons", "outbox", "boite d'envoi",
        )
        val EXPEDITEUR = listOf("From")
        val DESTINATAIRES = listOf("To", "Cc", "Bcc")
        val EN_TETES = listOf("From", "To", "Cc", "Bcc", "Subject", "Date", "Message-ID", "In-Reply-To", "References")
        val NOMS_ENVOYES = setOf(
            "sent", "sent items", "sent messages", "sent mail", "envoyés", "envoyes", "éléments envoyés", "messages envoyés",
        )
    }
}

/** Un mail mal formé reste dans la liste, avec ce qu'on a pu lire. Une connexion perdue arrête tout. */
internal fun <T> Folder.siLisible(sinon: T, lecture: () -> T): T = try {
    lecture()
} catch (e: FolderClosedException) {
    throw e
} catch (e: StoreClosedException) {
    throw e
} catch (e: MessageRemovedException) {
    throw e
} catch (_: MessagingException) {
    sinon
} catch (e: IOException) {
    // Angus Mail signale une coupure en pleine lecture par une erreur ordinaire.
    if (!isOpen) throw FolderClosedException(this, "connexion perdue", e)
    sinon
} catch (_: ParseException) {
    sinon
} catch (_: RuntimeException) {
    sinon
}
