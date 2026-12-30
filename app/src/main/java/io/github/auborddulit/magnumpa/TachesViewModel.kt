package io.github.auborddulit.magnumpa

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.liens.Conversation
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Piece
import io.github.auborddulit.magnumpa.mail.Releve
import io.github.auborddulit.magnumpa.nextcloud.Fichier
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import io.github.auborddulit.magnumpa.taches.Bilan
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Propositions
import io.github.auborddulit.magnumpa.taches.Stock
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Suivis
import io.github.auborddulit.magnumpa.taches.Tache
import io.github.auborddulit.magnumpa.taches.Tournee
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Un PDF ou une photo que l'utilisateur vient d'importer : choisi, photographié ou partagé depuis une autre app. */
class Document(val nom: String, val type: String, val octets: ByteArray)

/** Un fichier prêt à être ouvert dans le lecteur du téléphone. */
class Ouvrable(val fichier: File, val type: String)

/** Pourquoi un geste n'a pas abouti. Le bandeau dit ce qui s'est passé et quoi faire. */
enum class Raison { TROP_GROS, DISPARU, SANS_LECTEUR, TELEPHONE, ILLISIBLE, SANS_APPAREIL_PHOTO }

/** Ce que le bandeau doit dire, une fois. */
sealed interface Annonce {
    /** « Faire le point » a fini : [mails] vaut null s'il n'y a pas de boîte mail. */
    data class Relues(val taches: Int, val mails: Int?) : Annonce
    data class Relie(val tache: String, val lien: Lien) : Annonce
    data class Delie(val tache: String, val lien: Lien) : Annonce
    /** Une conversation écartée ; [avant] permet de revenir en arrière. */
    data class Ecartee(val tache: String, val avant: Suivi) : Annonce
    data class Range(val dossier: String) : Annonce
    data class Echec(val raison: Raison) : Annonce
    data class EchecNextcloud(val panne: Panne) : Annonce
    data class EchecBoite(val panne: PanneMail) : Annonce
}

/** Les tâches de la liste suivie, ce que l'app sait de chacune, et les gestes de l'utilisateur sur elles. */
class TachesViewModel(
    application: Application,
    private val stock: () -> Stock,
    private val tournee: () -> Tournee,
    private val fond: CoroutineDispatcher,
    private val suivis: () -> Suivis,
    private val enquete: () -> Enquete,
    /** L'attente après la dernière lettre écrite dans « Relier… », avant d'interroger la boîte. */
    private val reflexion: suspend () -> Unit = { delay(600) },
    /** Lit un fichier que l'utilisateur vient de choisir ou de partager. */
    private val lecteur: (Uri) -> Lu = { Importer.lire(application, it) },
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) : this(
        application,
        { Stock.duTelephone(application) },
        { Tournee(CoffreFort(application), Stock.duTelephone(application)) },
        Dispatchers.IO,
        { Suivis.duTelephone(application) },
        { Enquete(CoffreFort(application), Suivis.duTelephone(application), periode = { Preferences(application).periode }) },
    )

    /** Null tant que la liste n'a jamais été lue. */
    var taches: List<Tache>? by mutableStateOf(null)
        private set
    /** Quand les tâches affichées ont été lues, ou 0. */
    var luLe by mutableStateOf(0L)
        private set
    var enCours by mutableStateOf(false)
        private set
    /** Ce qui a empêché la dernière lecture. Les tâches affichées restent celles d'avant. */
    var panne: Panne? by mutableStateOf(null)
        private set

    /** Ce que l'app sait de chaque tâche : ses liens, ses mails liés, ses fichiers. */
    var suivi: Map<String, Suivi> by mutableStateOf(emptyMap())
        private set
    /** Où en est la lecture de la boîte : « tâche 2 sur 6 ». Null hors d'un passage. */
    var avancement: Pair<Int, Int>? by mutableStateOf(null)
        private set
    /** Ce qui a empêché de lire la boîte, ou les fichiers. Chaque tâche garde son dernier état connu. */
    var panneBoite: PanneMail? by mutableStateOf(null)
        private set
    var panneFichiers: Panne? by mutableStateOf(null)
        private set
    /** Les tâches dont la boîte est relue en ce moment, après un changement de lien. */
    var enRecherche: Set<String> by mutableStateOf(emptySet())
        private set

    /** La tâche ouverte et ses mails liés, tels qu'ils sont gardés sur le téléphone. */
    var ouverte: String? by mutableStateOf(null)
        private set
    var mails: List<Mail> by mutableStateOf(emptyList())
        private set

    /** Ce que la boîte propose pour le texte écrit dans « Relier… ». */
    var propositions: Propositions? by mutableStateOf(null)
        private set
    var propose by mutableStateOf(false)
        private set

    /** Le nom de ce qui est en train d'être rangé ou ouvert, le temps que ça dure. */
    var travail: String? by mutableStateOf(null)
        private set
    var annonce: Annonce? by mutableStateOf(null)
        private set
    /** Le fichier à ouvrir dans le lecteur du téléphone, tout de suite. */
    var aMontrer: Ouvrable? by mutableStateOf(null)
        private set

    private var charge = false
    private var question: Job? = null

    /** À chaque retour dans l'app : montre ce qui est gardé, puis relit la liste sans rien annoncer. */
    fun ouverture() = passer(annoncer = false)

    /** Le bouton « Faire le point ». */
    fun fairePoint() = passer(annoncer = true)

    /** Le compte ou la liste a changé : ce qui est affiché n'est plus bon. */
    fun changement() {
        taches = null
        luLe = 0
        panne = null
        charge = false
        viewModelScope.launch {
            // Sans Nextcloud, les fichiers vus et les dossiers fixés n'ont plus cours ; les liens restent.
            withContext(fond) { if (!enquete().nextcloud()) suivis().oublierLesFichiers() }
            relancer()
        }
    }

    /** La boîte, son dossier des envoyés ou la période de recherche a changé : les mails liés sont à relire. */
    fun relancer() {
        viewModelScope.launch {
            withContext(fond) { enquete().perime() }
            panneBoite = null
            panneFichiers = null
            suivi = withContext(fond) { suivis().tous() }
            recharger()
            passer(annoncer = false)
        }
    }

    fun annonceDite() { annonce = null }

    fun montre() { aMontrer = null }

    /** Le lecteur du téléphone n'a pas pu s'ouvrir. */
    fun sansLecteur() { aMontrer = null; annonce = Annonce.Echec(Raison.SANS_LECTEUR) }

    fun dire(raison: Raison) { annonce = Annonce.Echec(raison) }

    private fun passer(annoncer: Boolean) {
        if (enCours) return
        enCours = true
        viewModelScope.launch {
            if (!charge) {
                // D'abord ce qui est déjà sur le téléphone : l'accueil ne reste pas vide sans réseau.
                val (gardees, quand) = withContext(fond) { tournee().let { t -> (if (t.liste() != null) stock().taches() else null) to t.derniereLecture() } }
                if (quand > 0 && gardees != null) { taches = gardees; luLe = quand }
                charge = true
            }
            suivi = withContext(fond) { suivis().tous() }
            when (val bilan = withContext(fond) { tournee().relire() }) {
                Bilan.PasPret -> { taches = null; luLe = 0; panne = null }
                is Bilan.Lu -> {
                    taches = bilan.taches
                    luLe = bilan.quand
                    panne = null
                    val mails = enqueter(bilan.taches, tout = annoncer)
                    if (annoncer) annonce = Annonce.Relues(bilan.taches.size, mails)
                }
                is Bilan.Rate -> panne = bilan.panne
            }
            avancement = null
            enCours = false
        }
    }

    /**
     * La suite du passage : les fichiers et les mails. Demandée par « Faire le point », elle relit
     * tout ; faite d'office à l'ouverture, elle ne relit tout que si le dernier passage date, et
     * sinon seulement les tâches jamais cherchées. Rend le nombre de mails liés, ou null sans boîte.
     */
    private suspend fun enqueter(lues: List<Tache>, tout: Boolean): Int? {
        val connus = suivi
        val (aLaBoite, aFaire) = withContext(fond) {
            val e = enquete()
            val boite = e.boite() != null
            boite to if (tout || !e.recent()) lues else if (boite) lues.filter { (connus[it.cle]?.cherche ?: 0L) == 0L } else emptyList()
        }
        if (aFaire.isNotEmpty()) {
            val constat = withContext(fond) { enquete().passer(aFaire) { fait, sur -> if (aLaBoite) avancement = fait to sur } }
            suivi = withContext(fond) { suivis().tous() }
            panneBoite = constat.mail
            panneFichiers = constat.fichiers
            // Seul un passage complet et sans panne compte comme « récent ».
            if (aFaire.size == lues.size && constat.mail == null && constat.fichiers == null) withContext(fond) { enquete().passageFait() }
            recharger()
        }
        return if (aLaBoite) lues.sumOf { suivi[it.cle]?.mails?.size ?: 0 } else null
    }

    /** Ouvre une tâche : ses mails liés sont relus sur le téléphone, sans réseau. */
    fun ouvrir(cle: String) {
        if (ouverte != cle) mails = emptyList()
        ouverte = cle
        viewModelScope.launch { recharger() }
    }

    private suspend fun recharger() {
        val cle = ouverte ?: return
        val cles = suivi[cle]?.mails.orEmpty()
        val lus = withContext(fond) { suivis().mails(cles) }
        if (ouverte == cle) mails = lus
    }

    /** Ajoute un lien à une tâche : il s'applique tout de suite, et la boîte est relue pour elle. */
    fun relier(cle: String, lien: Lien) = changerLiens(cle, Annonce.Relie(cle, lien)) { it.copy(liens = it.liens + lien) }

    fun delier(cle: String, lien: Lien) = changerLiens(cle, Annonce.Delie(cle, lien)) { it.copy(liens = it.liens - lien) }

    /** « Annuler », dans le bandeau : défait le geste qu'il vient d'annoncer. */
    fun annuler(geste: Annonce) {
        when (geste) {
            is Annonce.Relie -> changerLiens(geste.tache, null) { it.copy(liens = it.liens - geste.lien) }
            is Annonce.Delie -> changerLiens(geste.tache, null) { it.copy(liens = it.liens + geste.lien) }
            is Annonce.Ecartee -> viewModelScope.launch {
                noter(geste.tache) { it.copy(ecartes = geste.avant.ecartes, mails = geste.avant.mails, jointes = geste.avant.jointes) }
                recharger()
            }
            else -> Unit
        }
    }

    private fun changerLiens(cle: String, dire: Annonce?, changement: (Suivi) -> Suivi) {
        viewModelScope.launch {
            if (!noter(cle, changement)) return@launch
            if (dire != null) annonce = dire
            chercher(cle)
        }
    }

    /** Relit la boîte pour une seule tâche, dont les liens viennent de changer. */
    private suspend fun chercher(cle: String) {
        val tache = taches?.firstOrNull { it.cle == cle } ?: return
        if (withContext(fond) { enquete().boite() } == null) return
        enRecherche = enRecherche + cle
        val constat = withContext(fond) { enquete().passer(listOf(tache)) }
        suivi = withContext(fond) { suivis().tous() }
        panneBoite = constat.mail
        enRecherche = enRecherche - cle
        recharger()
    }

    /** Écrit un changement dans le suivi d'une tâche. Faux, et le bandeau le dit, si le téléphone n'a pas pu le garder. */
    private suspend fun noter(cle: String, changement: (Suivi) -> Suivi): Boolean {
        val nouveau = withContext(fond) { suivis().changer(cle, changement) }
        if (nouveau == null) { annonce = Annonce.Echec(Raison.TELEPHONE); return false }
        suivi = suivi + (cle to nouveau)
        return true
    }

    /**
     * Écarte une conversation de la tâche : elle ne reviendra plus, ni ses réponses. Rien n'est
     * touché dans la boîte (règle 2) : c'est seulement l'app qui cesse de la montrer ici.
     */
    fun ecarter(cle: String, conversation: Conversation) {
        val avant = suivi[cle] ?: return
        val reperes = conversation.identifiants + conversation.mails.filter { it.identifiant.isEmpty() }.map { it.cle }
        val partis = conversation.mails.map { it.cle }.toSet()
        viewModelScope.launch {
            val fait = noter(cle) { s ->
                s.copy(ecartes = s.ecartes + reperes, mails = s.mails - partis, jointes = (s.jointes - conversation.mails.sumOf { it.pieces.size }).coerceAtLeast(0))
            }
            if (!fait) return@launch
            annonce = Annonce.Ecartee(cle, avant)
            recharger()
        }
    }

    /** Interroge la boîte sur ce qui est écrit dans « Relier… », une fois que l'utilisateur a fini d'écrire. */
    fun proposer(texte: String) {
        question?.cancel()
        val net = texte.trim()
        if (net.length < Lien.MOT_MIN) { propositions = null; propose = false; return }
        propose = true
        question = viewModelScope.launch {
            reflexion()
            val reponse = withContext(fond) { enquete().takeIf { it.boite() != null }?.proposer(net) }
            // Sans boîte, ou si elle ne répond pas, ce qui est écrit peut toujours être ajouté tel quel.
            propositions = (reponse as? Releve.Reussi)?.valeur ?: Propositions(net)
            propose = false
        }
    }

    fun fermerLesPropositions() {
        question?.cancel()
        propositions = null
        propose = false
    }

    /** Lit puis range un fichier que l'utilisateur vient de choisir ou de partager depuis une autre app. */
    fun importer(cle: String, uri: Uri) {
        if (travail != null) return
        travail = ""
        viewModelScope.launch {
            when (val lu = withContext(fond) { lecteur(uri) }) {
                is Lu.Pret -> deposer(cle, lu.document)
                Lu.TropGros -> annonce = Annonce.Echec(Raison.TROP_GROS)
                Lu.Illisible -> annonce = Annonce.Echec(Raison.ILLISIBLE)
            }
            travail = null
        }
    }

    /** Range dans le dossier de la tâche un PDF ou une photo que l'utilisateur vient d'importer. Permis en mode test (règle 5). */
    fun ranger(cle: String, document: Document) {
        if (travail != null) return
        travail = document.nom
        viewModelScope.launch {
            deposer(cle, document)
            travail = null
        }
    }

    /** Range la photo que l'appareil photo du téléphone vient d'écrire, telle quelle. */
    fun rangerLaPhoto(cle: String, fichier: File) {
        if (travail != null) return
        travail = fichier.name
        viewModelScope.launch {
            val photo = withContext(fond) { Importer.photoPrise(fichier) }
            if (photo != null) deposer(cle, photo) else annonce = Annonce.Echec(Raison.ILLISIBLE)
            travail = null
        }
    }

    private suspend fun deposer(cle: String, document: Document) {
        val tache = taches?.firstOrNull { it.cle == cle } ?: return
        travail = document.nom
        if (document.octets.size > Enquete.TAILLE_MAX) { annonce = Annonce.Echec(Raison.TROP_GROS); return }
        when (val resultat = withContext(fond) { enquete().ranger(tache, document.nom, document.octets, document.type) }) {
            is Resultat.Reussi -> {
                suivi = withContext(fond) { suivis().tous() }
                annonce = Annonce.Range(resultat.valeur.first)
            }
            is Resultat.Rate -> annonce = Annonce.EchecNextcloud(resultat.panne)
        }
    }

    /** Va chercher un fichier du dossier de la tâche, pour l'ouvrir dans le lecteur du téléphone. */
    fun montrer(cle: String, fichier: Fichier) {
        val tache = taches?.firstOrNull { it.cle == cle } ?: return
        preparer(fichier.nom, fichier.type) {
            when (val r = enquete().fichier(tache, fichier.nom)) {
                is Resultat.Reussi -> r.valeur to null
                is Resultat.Rate -> null to Annonce.EchecNextcloud(r.panne)
            }
        }
    }

    /** Va chercher une pièce jointe dans la boîte, sans rien y marquer, pour l'ouvrir dans le lecteur du téléphone. */
    fun montrer(mail: Mail, piece: Piece) {
        preparer(piece.nom, piece.type) {
            when (val r = enquete().piece(mail, piece)) {
                is Releve.Reussi -> r.valeur to null
                is Releve.Rate -> null to Annonce.EchecBoite(r.panne)
            }
        }
    }

    /** [lire] rend les octets, ou la panne à annoncer ; ni l'un ni l'autre : le fichier a disparu, ou il est trop gros. */
    private fun preparer(nom: String, type: String, lire: () -> Pair<ByteArray?, Annonce?>) {
        if (travail != null) return
        travail = nom
        viewModelScope.launch {
            val (octets, echec) = withContext(fond) { lire() }
            when {
                octets != null -> {
                    val pret = withContext(fond) { poser(nom, octets) }
                    if (pret != null) aMontrer = Ouvrable(pret, type) else annonce = Annonce.Echec(Raison.TELEPHONE)
                }
                // Disparu, ou trop gros pour être ouvert d'ici : le bandeau le dit, sans rien tronquer.
                else -> annonce = echec ?: Annonce.Echec(Raison.DISPARU)
            }
            travail = null
        }
    }

    /** Pose le fichier dans un coin de l'app que le lecteur du téléphone peut lire. Le précédent est retiré. */
    private fun poser(nom: String, octets: ByteArray): File? = try {
        val dossier = File(getApplication<Application>().cacheDir, DOSSIER_OUVERTS)
        dossier.deleteRecursively()
        dossier.mkdirs()
        File(dossier, nom.replace('/', ' ').ifBlank { "document" }).also { it.writeBytes(octets) }
    } catch (_: IOException) {
        null
    }

    companion object {
        /** Dans le cache de l'app : le fichier que le lecteur du téléphone est en train de montrer. */
        const val DOSSIER_OUVERTS = "ouverts"
    }
}
