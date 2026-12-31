package io.github.auborddulit.magnumpa

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Assistant
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.Issue
import io.github.auborddulit.magnumpa.ia.Depot
import io.github.auborddulit.magnumpa.ia.ContactWeb
import io.github.auborddulit.magnumpa.ia.Cherche
import io.github.auborddulit.magnumpa.ia.PanneIa
import io.github.auborddulit.magnumpa.liens.Conversation
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.mail.DossierVu
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Piece
import io.github.auborddulit.magnumpa.mail.Releve
import io.github.auborddulit.magnumpa.nextcloud.Fichier
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.passage.Verrou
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
import kotlinx.coroutines.flow.drop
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
    /** « Faire le point » a fini, avec l'assistant : combien de points il a refaits. */
    data class Points(val faits: Int) : Annonce
    data class Repondu(val tache: String, val question: String, val reponse: String) : Annonce
    /** « Oui, lis-les » : les mails ramenés par des mots seuls peuvent partir vers l'IA. */
    data class Accepte(val tache: String) : Annonce
    /** Le texte d'un brouillon vient d'être copié : sa carte quitte « À toi ». */
    data class Copie(val tache: String, val brouillon: String) : Annonce
    /** Un brouillon réécrit ; [avant] permet de revenir en arrière. */
    data class Retouche(val tache: String, val avant: Brouillon, val libelle: String) : Annonce
    data class EchecIa(val panne: PanneIa) : Annonce
    /** Un brouillon vient d'être déposé dans la boîte. Ce geste ne s'annule pas : l'app ne supprime rien. */
    data class Depose(val dossier: String, val boite: String, val encore: Boolean) : Annonce
    data class EchecDepot(val panne: PanneMail?) : Annonce
    /** [web] : le lien vient d'un contact trouvé sur le Web, que l'utilisateur vient de rattacher. */
    data class Relie(val tache: String, val lien: Lien, val web: Boolean = false) : Annonce
    /** Une recherche sur le Web a trouvé des contacts : ils sont sur l'écran de la tâche, à vérifier. */
    data class Trouves(val contacts: Int) : Annonce
    data class Delie(val tache: String, val lien: Lien) : Annonce
    /** Une conversation écartée ; [avant] permet de revenir en arrière. */
    data class Ecartee(val tache: String, val avant: Suivi) : Annonce
    data class Range(val dossier: String) : Annonce
    data class Echec(val raison: Raison) : Annonce
    data class EchecNextcloud(val panne: Panne) : Annonce
    data class EchecBoite(val panne: PanneMail) : Annonce
    /** Un passage automatique est en train de se faire : « Faire le point » attendra qu'il ait fini. */
    data object Occupe : Annonce
}

/** Ce que le premier « Faire le point » annonce avant d'envoyer quoi que ce soit : les tâches qui partent, et celles qui restent. */
/** Un dépôt qui attend que l'utilisateur montre le dossier des brouillons. */
class DossierAChoisir(val tache: String, val brouillon: String, val dossiers: List<DossierVu>)

class Depart(val partantes: List<Tache>, val sansLien: List<String>)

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
    private val assistant: () -> Assistant = { Assistant.duTelephone(application) },
    private val preferences: Preferences = Preferences(application),
    /** Le temps laissé à « Annuler », dans le bandeau, avant de rappeler l'IA ou d'écrire dans la note. */
    private val patience: suspend () -> Unit = { delay(11_000) },
    /** Un seul passage à la fois, y compris avec ceux qu'Android lance tout seul. */
    private val verrou: Verrou = Verrou(),
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) : this(
        application,
        { Stock.duTelephone(application) },
        { Tournee(CoffreFort(application), Stock.duTelephone(application)) },
        Dispatchers.IO,
        { Suivis.duTelephone(application) },
        { Enquete(CoffreFort(application), Suivis.duTelephone(application), periode = { Preferences(application).periode }) },
        verrou = Verrou.commun,
    )

    init {
        // Un passage vient de se faire sans écran, app ouverte : on montre ce qu'il a trouvé.
        viewModelScope.launch { verrou.faits.drop(1).collect { if (aReprendre) reprendre() else passer(annoncer = false) } }
    }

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

    /** Vrai s'il y a une clé Claude : sans elle, l'app montre les tâches, les mails et les fichiers, sans avis. */
    var cleIa by mutableStateOf(false)
        private set
    var modeTest by mutableStateOf(true)
        private set
    /** Ce qui a arrêté l'assistant pour toutes les tâches : clé refusée, crédit, limite du jour… */
    var panneIa: PanneIa? by mutableStateOf(null)
        private set
    /** Ce qui a empêché le point d'une tâche en particulier. Elle garde son dernier point. */
    var rates: Map<String, PanneIa> by mutableStateOf(emptyMap())
        private set
    /** Les tâches dont le point est en train de se faire : « Je prépare la suite… ». */
    var enPoint: Set<String> by mutableStateOf(emptySet())
        private set
    /** Avant le tout premier envoi à l'IA : ce qui va partir, à confirmer. */
    var depart: Depart? by mutableStateOf(null)
        private set
    /** Les appels à l'IA déjà faits aujourd'hui. */
    var appels by mutableStateOf(0)
        private set
    /** Les recherches sur le Web déjà faites aujourd'hui. */
    var recherches by mutableStateOf(0)
        private set
    /** La tâche pour laquelle une recherche sur le Web est en cours. */
    var enRechercheWeb: String? by mutableStateOf(null)
        private set
    /** La dernière recherche n'a rien trouvé de sûr, ou n'a pas pu se faire. */
    var rienTrouve by mutableStateOf(false)
        private set
    var panneRecherche: PanneIa? by mutableStateOf(null)
        private set
    /** Le brouillon en cours de réécriture. */
    var enRetouche: String? by mutableStateOf(null)
        private set

    private var charge = false
    /** Un réglage a changé pendant un passage : ce passage ne l'a pas vu, un autre doit suivre. */
    private var aReprendre = false
    /** Les tâches dont les mails n'ont pas pu être lus au dernier passage : leur point ne se refait pas. */
    private var nonLues: Set<String> = emptySet()
    private var question: Job? = null
    private val suites = mutableMapOf<String, Job>()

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
            passer(annoncer = false, tenir = true)
        }
    }

    private fun reprendre() {
        aReprendre = false
        relancer()
    }

    fun annonceDite() { annonce = null }

    /** La clé, le mode test ou une limite a changé dans les réglages. */
    fun rafraichirIa() {
        viewModelScope.launch { lireLesReglages() }
    }

    private suspend fun lireLesReglages() {
        modeTest = preferences.modeTest
        val (cle, faits, cherchees) = withContext(fond) { assistant().let { Triple(it.cle() != null, it.appelsDuJour(), it.recherchesDuJour()) } }
        cleIa = cle
        appels = faits
        recherches = cherchees
        if (!cle) { panneIa = null; rates = emptyMap() }
        // Ce qui a bloqué le dernier passage fait sans écran : l'accueil dit quoi faire.
        else if (panneIa == null) panneIa = preferences.blocage?.let { nom -> PanneIa.entries.firstOrNull { it.name == nom } }
    }

    /** La clé vient d'être changée : la panne affichée n'a plus cours. */
    fun cleChangee() {
        panneIa = null
        preferences.blocage = null
        rafraichirIa()
    }

    /** L'utilisateur vient de quitter le mode test, ou d'y revenir. Hors du mode test, mon bloc est écrit dans les notes. */
    fun changerDeMode(test: Boolean) {
        preferences.modeTest = test
        modeTest = test
        if (!test) viewModelScope.launch { synchroniser(taches.orEmpty()) }
    }

    fun montre() { aMontrer = null }

    /** Le lecteur du téléphone n'a pas pu s'ouvrir. */
    fun sansLecteur() { aMontrer = null; annonce = Annonce.Echec(Raison.SANS_LECTEUR) }

    fun dire(raison: Raison) { annonce = Annonce.Echec(raison) }

    /** [tenir] : si un passage est déjà en cours, en refaire un juste après, au lieu d'y renoncer. */
    private fun passer(annoncer: Boolean, tenir: Boolean = false) {
        if (enCours) { if (tenir) aReprendre = true; return }
        if (!verrou.prendre()) {
            if (tenir) aReprendre = true
            if (annoncer) annonce = Annonce.Occupe
            return
        }
        enCours = true
        viewModelScope.launch {
            try {
                passage(annoncer)
            } finally {
                verrou.rendre()
                avancement = null
                enCours = false
            }
            if (aReprendre) reprendre()
        }
    }

    private suspend fun passage(annoncer: Boolean) {
        run {
            if (!charge) {
                // D'abord ce qui est déjà sur le téléphone : l'accueil ne reste pas vide sans réseau.
                val (gardees, quand) = withContext(fond) { tournee().let { t -> (if (t.liste() != null) stock().taches() else null) to t.derniereLecture() } }
                if (quand > 0 && gardees != null) { taches = gardees; luLe = quand }
                charge = true
            }
            suivi = withContext(fond) { suivis().tous() }
            lireLesReglages()
            when (val bilan = withContext(fond) { tournee().relire() }) {
                Bilan.PasPret -> { taches = null; luLe = 0; panne = null }
                is Bilan.Lu -> {
                    taches = bilan.taches
                    luLe = bilan.quand
                    panne = null
                    val mails = enqueter(bilan.taches, tout = annoncer)
                    // L'IA n'est appelée que par « Faire le point » : jamais d'office à l'ouverture de l'app.
                    val points = if (annoncer && panneFichiers == null && (panneBoite == null || nonLues.isNotEmpty())) lancerLesPoints(bilan.taches.filterNot { it.cle in nonLues }) else null
                    if (annoncer && depart == null) annonce = if (points != null) Annonce.Points(points) else Annonce.Relues(bilan.taches.size, mails)
                }
                is Bilan.Rate -> panne = bilan.panne
            }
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
            nonLues = constat.ratees
            panneFichiers = constat.fichiers
            // Seul un passage complet et sans panne compte comme « récent ».
            if (aFaire.size == lues.size && constat.mail == null && constat.fichiers == null) withContext(fond) { enquete().passageFait() }
            recharger()
        }
        return if (aLaBoite) lues.sumOf { suivi[it.cle]?.mails?.size ?: 0 } else null
    }

    /**
     * La fin du passage, avec une clé Claude : le point des tâches reliées dont quelque chose a changé.
     * Rend le nombre de points faits ; null sans clé, ou si le premier envoi attend l'accord de l'utilisateur.
     */
    private suspend fun lancerLesPoints(lues: List<Tache>): Int? {
        if (!cleIa) return null
        val partantes = withContext(fond) { assistant().partantes(lues) }
        suivi = withContext(fond) { suivis().tous() }
        if (partantes.isNotEmpty() && !preferences.annonceFaite) {
            depart = Depart(partantes, lues.filter { suivi[it.cle]?.aRelier != false }.map { it.titre })
            return null
        }
        val faits = pointer(partantes)
        synchroniser(lues - partantes.toSet())
        return faits
    }

    /** « Continuer », dans l'annonce du premier passage : l'accord est noté, et les points se font. */
    fun partir() {
        val prevu = depart ?: return
        depart = null
        if (enCours) return
        if (!verrou.prendre()) { annonce = Annonce.Occupe; return }
        preferences.annonceFaite = true
        enCours = true
        viewModelScope.launch {
            try {
                val faits = pointer(prevu.partantes)
                synchroniser(taches.orEmpty() - prevu.partantes.toSet())
                annonce = Annonce.Points(faits)
            } finally {
                verrou.rendre()
                avancement = null
                enCours = false
            }
        }
    }

    /** « Annuler », dans l'annonce du premier passage : rien ne part. */
    fun rester() { depart = null }

    /** Fait le point des tâches données, l'une après l'autre. Une panne qui les touche toutes arrête la série. */
    private suspend fun pointer(aFaire: List<Tache>): Int {
        var faits = 0
        if (aFaire.isNotEmpty()) { panneIa = null; preferences.blocage = null }
        for ((i, tache) in aFaire.withIndex()) {
            if (aFaire.size > 1) avancement = i + 1 to aFaire.size
            enPoint = enPoint + tache.cle
            val issue = withContext(fond) { assistant().point(tache) }
            enPoint = enPoint - tache.cle
            suivi = suivi + (tache.cle to withContext(fond) { suivis().lire(tache.cle) })
            when (issue) {
                Issue.Fait -> { faits++; rates = rates - tache.cle }
                Issue.RienDeNeuf, Issue.PasPrete -> rates = rates - tache.cle
                is Issue.Rate -> if (issue.panne in Assistant.PAR_TACHE) rates = rates + (tache.cle to issue.panne) else { panneIa = issue.panne; break }
            }
        }
        appels = withContext(fond) { assistant().appelsDuJour() }
        return faits
    }

    /** Hors du mode test : remet à jour mon bloc dans la note des tâches où il ne dit plus ce que je sais. */
    private suspend fun synchroniser(aVoir: List<Tache>) {
        if (modeTest) return
        val connus = suivi
        withContext(fond) {
            val a = assistant()
            aVoir.filterNot { a.aJour(it, connus[it.cle] ?: Suivi(it.cle)) }.forEach { a.ecrireLeBloc(it) }
        }
    }

    /**
     * Répond à une question, depuis sa carte. La réponse s'applique tout de suite ; une fois toutes
     * les questions de la tâche réglées, le point se refait, après le temps laissé à « Annuler ».
     */
    fun repondre(cle: String, question: String, reponse: String) {
        val net = reponse.trim()
        if (net.isEmpty()) return
        viewModelScope.launch {
            if (!noter(cle) { s -> s.copy(avis = s.avis?.avecReponse(question, net)) }) return@launch
            annonce = Annonce.Repondu(cle, question, net)
            suite(cle, point = suivi[cle]?.avis?.toutRepondu == true)
        }
    }

    /** « Oui, lis-les » : les mails ramenés par des mots seuls peuvent partir, et le point de la tâche se fait. */
    fun lireTout(cle: String) {
        viewModelScope.launch {
            if (!noter(cle) { it.copy(lisTout = true) }) return@launch
            annonce = Annonce.Accepte(cle)
            // Le tout premier envoi passe par l'annonce de « Faire le point ».
            if (preferences.annonceFaite) suite(cle, point = true)
        }
    }

    /** Ce qui suit un geste, une fois passé le temps de « Annuler » : le point de la tâche, ou seulement la note à jour. */
    private fun suite(cle: String, point: Boolean) {
        suites.remove(cle)?.cancel()
        val pointer = point && cleIa
        if (pointer) enPoint = enPoint + cle
        suites[cle] = viewModelScope.launch {
            try {
                patience()
                val tache = taches?.firstOrNull { it.cle == cle } ?: return@launch
                if (pointer) pointer(listOf(tache)) else synchroniser(listOf(tache))
            } finally {
                enPoint = enPoint - cle
            }
        }
    }

    /** Le texte d'un brouillon vient d'être copié : il est réglé, sa carte quitte « À toi ». */
    fun copie(cle: String, brouillon: String) {
        viewModelScope.launch {
            if (noter(cle) { s -> s.copy(avis = s.avis?.let { a -> a.copy(brouillons = a.brouillons.map { if (it.id == brouillon) it.copy(regle = true) else it }) }) }) {
                annonce = Annonce.Copie(cle, brouillon)
            }
        }
    }

    /** Le brouillon en train d'être déposé. */
    var enDepot by mutableStateOf<String?>(null)
        private set
    /** Le serveur ne dit pas où vont les brouillons : l'utilisateur montre le dossier, une fois. */
    var dossierAChoisir by mutableStateOf<DossierAChoisir?>(null)
        private set
    /** Le dernier dépôt raté, par brouillon : l'écran dit pourquoi et propose de réessayer. */
    var depotsRates by mutableStateOf<Map<String, PanneMail>>(emptyMap())
        private set

    fun laisserLeDossier() { dossierAChoisir = null }

    /**
     * « Déposer » : met le brouillon dans le dossier des brouillons de la boîte, et rien d'autre.
     * Toujours à la demande de l'utilisateur, jamais d'office ; permis en mode test.
     */
    fun deposer(cle: String, brouillon: String, dossier: String? = null) {
        if (enDepot != null) return
        enDepot = brouillon
        dossierAChoisir = null
        viewModelScope.launch {
            val issue = withContext(fond) { assistant().deposer(cle, brouillon, dossier) }
            suivi = suivi + (cle to withContext(fond) { suivis().lire(cle) })
            when (issue) {
                is Depot.Fait -> { depotsRates = depotsRates - brouillon; annonce = Annonce.Depose(issue.dossier, issue.boite, issue.encore) }
                is Depot.AChoisir -> dossierAChoisir = DossierAChoisir(cle, brouillon, issue.dossiers)
                is Depot.Rate -> { depotsRates = depotsRates + (brouillon to issue.panne); annonce = Annonce.EchecDepot(issue.panne) }
                Depot.Refuse -> annonce = Annonce.EchecDepot(null)
            }
            enDepot = null
        }
    }

    /**
     * « Chercher » : une recherche de contacts sur le Web pour cette tâche. Toujours à la demande de
     * l'utilisateur, après son accord, jamais pendant un passage. Rien n'est rattaché d'office.
     */
    fun chercherSurLeWeb(cle: String, demande: String) {
        val tache = taches?.firstOrNull { it.cle == cle } ?: return
        if (enRechercheWeb != null) return
        enRechercheWeb = cle
        rienTrouve = false
        panneRecherche = null
        viewModelScope.launch {
            val issue = withContext(fond) { assistant().chercher(tache, demande) }
            recherches = withContext(fond) { assistant().recherchesDuJour() }
            when (issue) {
                is Cherche.Fait -> if (issue.trouvaille.contacts.isEmpty()) rienTrouve = true else {
                    suivi = suivi + (cle to withContext(fond) { suivis().lire(cle) })
                    annonce = Annonce.Trouves(issue.trouvaille.contacts.size)
                }
                is Cherche.Rate -> panneRecherche = issue.panne
                Cherche.Refuse -> Unit
            }
            enRechercheWeb = null
        }
    }

    /** L'écran de la recherche est quitté, ou la demande change : ce que la dernière a dit ne s'affiche plus. */
    fun oublierLaRecherche() { rienTrouve = false; panneRecherche = null }

    /** « Rattacher » un contact trouvé sur le Web : son adresse, sinon son site, rejoint les liens de la tâche. */
    fun rattacher(cle: String, contact: ContactWeb) {
        val lien = contact.lien ?: return
        changerLiens(cle, Annonce.Relie(cle, lien, web = true)) { it.copy(liens = it.liens + lien) }
    }

    /** Réécrit un brouillon : « Plus court », « Plus ferme »… Compte comme un appel à l'IA. */
    fun retoucher(cle: String, brouillon: String, demande: String, libelle: String) {
        if (enRetouche != null || demande.isBlank()) return
        val avant = suivi[cle]?.avis?.brouillons?.firstOrNull { it.id == brouillon } ?: return
        enRetouche = brouillon
        viewModelScope.launch {
            val issue = withContext(fond) { assistant().retoucher(cle, brouillon, demande.trim()) }
            suivi = suivi + (cle to withContext(fond) { suivis().lire(cle) })
            appels = withContext(fond) { assistant().appelsDuJour() }
            when (issue) {
                Issue.Fait -> annonce = Annonce.Retouche(cle, avant, libelle)
                is Issue.Rate -> annonce = Annonce.EchecIa(issue.panne)
                else -> Unit
            }
            enRetouche = null
        }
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
            is Annonce.Repondu -> {
                suites.remove(geste.tache)?.cancel()
                viewModelScope.launch { noter(geste.tache) { s -> s.copy(avis = s.avis?.avecReponse(geste.question, null)) } }
            }
            is Annonce.Accepte -> {
                suites.remove(geste.tache)?.cancel()
                viewModelScope.launch { noter(geste.tache) { it.copy(lisTout = false) } }
            }
            is Annonce.Copie -> viewModelScope.launch {
                noter(geste.tache) { s -> s.copy(avis = s.avis?.let { a -> a.copy(brouillons = a.brouillons.map { if (it.id == geste.brouillon) it.copy(regle = false) else it }) }) }
            }
            is Annonce.Retouche -> viewModelScope.launch { noter(geste.tache) { s -> s.copy(avis = s.avis?.avecBrouillon(geste.avant)) } }
            else -> Unit
        }
    }

    private fun changerLiens(cle: String, dire: Annonce?, changement: (Suivi) -> Suivi) {
        viewModelScope.launch {
            // De nouveaux liens ramènent d'autres mails : ceux qu'ont ramenés des mots seuls sont à revoir avant de partir.
            if (!noter(cle) { changement(it).copy(lisTout = false, touche = true) }) return@launch
            if (dire != null) annonce = dire
            chercher(cle)
            // Hors du mode test, les liens sont recopiés dans la note : ils survivent à un changement de téléphone.
            taches?.firstOrNull { it.cle == cle }?.let { synchroniser(listOf(it)) }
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
        nonLues = nonLues - cle + constat.ratees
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
