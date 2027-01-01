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
import io.github.auborddulit.magnumpa.ia.Lecture
import io.github.auborddulit.magnumpa.ia.PanneIa
import io.github.auborddulit.magnumpa.ia.PieceJointe
import io.github.auborddulit.magnumpa.ia.Travail
import io.github.auborddulit.magnumpa.liens.Conversation
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.Mail
import io.github.auborddulit.magnumpa.mail.DossierVu
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.mail.Piece
import io.github.auborddulit.magnumpa.mail.Releve
import io.github.auborddulit.magnumpa.nextcloud.Fichier
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.passage.Ronde
import io.github.auborddulit.magnumpa.passage.Verrou
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import io.github.auborddulit.magnumpa.taches.Bilan
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Pannes
import io.github.auborddulit.magnumpa.taches.Propositions
import io.github.auborddulit.magnumpa.taches.Remarque
import io.github.auborddulit.magnumpa.taches.Stock
import io.github.auborddulit.magnumpa.taches.Suivi
import io.github.auborddulit.magnumpa.taches.Suivis
import io.github.auborddulit.magnumpa.taches.Tache
import io.github.auborddulit.magnumpa.taches.Tournee
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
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

/** Ce qu'un passage est en train de faire : relire la liste, lire les mails, ou faire le point. */
enum class Phase { TACHES, MAILS, POINTS }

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
    /** Un fichier à joindre est introuvable : le brouillon n'a pas été déposé. */
    data class SansPiece(val nom: String) : Annonce
    data object MailTropLourd : Annonce
    /** Une remarque est notée, mais ne peut pas être prise en compte tout de suite. */
    data object RemarqueNotee : Annonce
    /** Une remarque retirée ; elle peut revenir. */
    data class RemarqueRetiree(val tache: String, val remarque: Remarque) : Annonce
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

/** Un dépôt qui attend que l'utilisateur montre le dossier des brouillons. */
class DossierAChoisir(val tache: String, val brouillon: String, val dossiers: List<DossierVu>)

/** Ce que le premier « Faire le point » annonce avant d'envoyer quoi que ce soit : les tâches qui partent, et celles qui restent. */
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
        viewModelScope.launch { verrou.faits.drop(1).collect { if (aReprendre) reprendre() else montrer() } }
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

    /** Un réglage a changé pendant un passage : ce passage ne l'a pas vu, un autre doit suivre. */
    private var aReprendre = false
    /** Les tâches dont les mails n'ont pas pu être lus au dernier passage : leur point ne se refait pas. */
    var nonLues: Set<String> by mutableStateOf(emptySet())
        private set
    /** Les tâches dont quelque chose a changé depuis leur point. Rien ne repart tout seul : l'écran le dit. */
    var bougees: Set<String> by mutableStateOf(emptySet())
        private set
    /** Ce qu'un passage est en train de faire. */
    var phase by mutableStateOf(Phase.TACHES)
        private set
    /** Les tâches que ce passage doit encore regarder, dans l'ordre : la première est en cours. */
    var enAttente: List<String> by mutableStateOf(emptyList())
        private set
    /** Ce que l'assistant fait pour une tâche dont le point se prépare. */
    var etapes: Map<String, Travail> by mutableStateOf(emptyMap())
        private set
    private var question: Job? = null
    private val suites = mutableMapOf<String, Job>()

    /**
     * À chaque retour dans l'app : montre ce qui est gardé sur le téléphone, et rien d'autre. Ni le
     * Nextcloud, ni la boîte, ni Claude ne sont appelés sans un geste (décidé le 01/01/2027).
     */
    fun ouverture() {
        if (enCours) return
        viewModelScope.launch {
            montrer()
            // La toute première lecture de la liste choisie a été coupée : sans elle, l'accueil resterait vide.
            if (taches == null && panne == null && withContext(fond) { tournee().liste() != null }) passer(annoncer = false)
        }
    }

    /** Affiche ce que le téléphone garde : les tâches, leur suivi, et ce que le dernier passage n'a pas pu lire. */
    private suspend fun montrer() {
        val (gardees, quand) = withContext(fond) { tournee().let { t -> (if (t.liste() != null) stock().taches() else null) to t.derniereLecture() } }
        taches = gardees.takeIf { quand > 0 }
        luLe = if (taches == null) 0 else quand
        val pannes = withContext(fond) { enquete().pannes() }
        panne = pannes.taches
        panneBoite = pannes.boite
        panneFichiers = pannes.fichiers
        nonLues = pannes.nonLues
        suivi = withContext(fond) { suivis().tous() }
        lireLesReglages()
        recharger()
        jauger()
    }

    private suspend fun retenirLesPannes() {
        val pannes = Pannes(panne, panneBoite, panneFichiers, nonLues)
        withContext(fond) { enquete().retenir(pannes) }
    }

    /** Regarde quelles tâches ont changé depuis leur point, d'après ce qui est déjà lu. */
    private suspend fun jauger() {
        val lues = taches.orEmpty()
        val connus = suivi
        bougees = withContext(fond) { assistant().bougees(lues, connus) }
    }

    /** Le bouton « Faire le point ». */
    fun fairePoint() = passer(annoncer = true)

    /** Le compte ou la liste a changé : ce qui est affiché n'est plus bon. */
    fun changement() {
        taches = null
        luLe = 0
        panne = null
        viewModelScope.launch {
            // Sans Nextcloud, les fichiers vus et les dossiers fixés n'ont plus cours ; les liens restent.
            withContext(fond) { if (!enquete().nextcloud()) suivis().oublierLesFichiers() }
            relancer()
        }
    }

    /** La boîte, son dossier des envoyés ou la période de recherche a changé : les mails liés sont à relire. */
    fun relancer() {
        viewModelScope.launch {
            withContext(fond) { enquete().retenir(Pannes()) }
            panneBoite = null
            panneFichiers = null
            nonLues = emptySet()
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
        viewModelScope.launch { lireLesReglages(); jauger() }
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
                fini()
            }
            if (aReprendre) reprendre()
        }
    }

    /** Vrai une fois que l'utilisateur a accepté le tout premier envoi à Claude. */
    val accord: Boolean get() = preferences.annonceFaite

    private fun fini() {
        avancement = null
        enAttente = emptyList()
        enCours = false
    }

    /** Les décisions qui attendent l'utilisateur pour une tâche, et où elle en est. */
    fun decisions(tache: Tache, boite: Boolean): List<Decision> = decisionsDe(tache, suivi[tache.cle], boite, tache.cle in enPoint)

    fun etat(tache: Tache, boite: Boolean): Etat = etatDe(
        decisions(tache, boite), suivi[tache.cle],
        occupe = tache.cle in enPoint || tache.cle in enAttente || tache.cle in enRecherche, rate = tache.cle in nonLues || tache.cle in rates,
        bouge = tache.cle in bougees,
    )

    private suspend fun passage(annoncer: Boolean) {
        run {
            phase = Phase.TACHES
            // D'abord ce qui est déjà sur le téléphone : l'accueil ne reste pas vide sans réseau.
            montrer()
            when (val bilan = withContext(fond) { tournee().relire() }) {
                Bilan.PasPret -> { taches = null; luLe = 0; panne = null }
                is Bilan.Lu -> {
                    taches = bilan.taches
                    luLe = bilan.quand
                    panne = null
                    val mails = enqueter(bilan.taches)
                    // Claude n'est appelé que si l'utilisateur a touché « Faire le point », pas après un réglage changé.
                    val points = if (annoncer && panneFichiers == null && (panneBoite == null || nonLues.isNotEmpty())) lancerLesPoints(bilan.taches.filterNot { it.cle in nonLues }) else null
                    if (annoncer && depart == null) annonce = if (points != null) Annonce.Points(points) else Annonce.Relues(bilan.taches.size, mails)
                }
                is Bilan.Rate -> panne = bilan.panne
            }
            retenirLesPannes()
            jauger()
        }
    }

    /**
     * La suite du passage : les fichiers et les mails de chaque tâche. Rend le nombre de mails liés,
     * ou null sans boîte.
     */
    private suspend fun enqueter(aFaire: List<Tache>): Int? {
        val aLaBoite = withContext(fond) { enquete().boite() != null }
        if (aFaire.isNotEmpty()) {
            if (aLaBoite) { phase = Phase.MAILS; enAttente = aFaire.map { it.cle } }
            val constat = withContext(fond) {
                enquete().passer(aFaire) { fait, sur -> if (aLaBoite) { avancement = fait to sur; enAttente = aFaire.drop(fait - 1).map { it.cle } } }
            }
            avancement = null
            enAttente = emptyList()
            suivi = withContext(fond) { suivis().tous() }
            panneBoite = constat.mail
            nonLues = constat.ratees
            panneFichiers = constat.fichiers
            recharger()
        }
        return if (aLaBoite) aFaire.sumOf { suivi[it.cle]?.mails?.size ?: 0 } else null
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
        val faits = pointer(partantes, passage = true)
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
                val faits = pointer(prevu.partantes, passage = true)
                synchroniser(taches.orEmpty() - prevu.partantes.toSet())
                annonce = Annonce.Points(faits)
            } finally {
                verrou.rendre()
                fini()
            }
        }
    }

    /** « Annuler », dans l'annonce du premier passage : rien ne part. */
    fun rester() { depart = null }

    /**
     * Fait le point des tâches données, l'une après l'autre. Une panne qui les touche toutes arrête la
     * série. Hors d'un [passage], c'est la suite d'un geste : l'avancement affiché n'est pas le sien.
     */
    private suspend fun pointer(aFaire: List<Tache>, passage: Boolean): Int {
        var faits = 0
        if (aFaire.isNotEmpty()) { panneIa = null; preferences.blocage = null }
        if (passage) phase = Phase.POINTS
        for ((i, tache) in aFaire.withIndex()) {
            if (passage) { avancement = i + 1 to aFaire.size; enAttente = aFaire.drop(i).map { it.cle } }
            enPoint = enPoint + tache.cle
            val issue = withContext(fond) { assistant().point(tache) { etapes = etapes + (tache.cle to it) } }
            etapes = etapes - tache.cle
            // Un geste a relancé le point de cette tâche entre-temps : il reste en préparation.
            if (passage && tache.cle !in suites) enPoint = enPoint - tache.cle
            suivi = suivi + (tache.cle to withContext(fond) { suivis().lire(tache.cle) })
            when (issue) {
                Issue.Fait -> { faits++; rates = rates - tache.cle }
                Issue.RienDeNeuf, Issue.PasPrete -> rates = rates - tache.cle
                is Issue.Rate -> if (issue.panne in Assistant.PAR_TACHE) rates = rates + (tache.cle to issue.panne) else {
                    panneIa = issue.panne
                    if (issue.panne in Ronde.IA_BLOQUANTES) preferences.blocage = issue.panne.name
                    break
                }
            }
        }
        if (passage) { avancement = null; enAttente = emptyList() }
        appels = withContext(fond) { assistant().appelsDuJour() }
        jauger()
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

    /**
     * Ce qui suit un geste, une fois passé le temps de « Annuler » : le point de la tâche, ou seulement
     * la note à jour. [attendre] est faux pour une remarque : elle se retire d'un geste, rien ne presse d'« Annuler ».
     */
    private fun suite(cle: String, point: Boolean, attendre: Boolean = true) {
        suites.remove(cle)?.cancel()
        val pointer = point && cleIa
        if (pointer) enPoint = enPoint + cle
        val travail = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val moi = coroutineContext[Job]
            try {
                if (attendre) patience()
                val tache = taches?.firstOrNull { it.cle == cle } ?: return@launch
                if (pointer) pointer(listOf(tache), passage = false) else synchroniser(listOf(tache))
            } finally {
                // Un geste plus récent a pris la suite : c'est à lui de dire quand la tâche est prête.
                if (suites[cle] === moi || suites[cle] == null) { suites.remove(cle); enPoint = enPoint - cle }
            }
        }
        suites[cle] = travail
        travail.start()
    }

    /** « Corrige-moi ou précise… » : la remarque vaut pour cette tâche, jusqu'à ce que l'utilisateur la retire. Le point se refait aussitôt. */
    fun remarquer(cle: String, texte: String) {
        val net = texte.trim().take(REMARQUE_MAX)
        if (net.isEmpty()) return
        viewModelScope.launch {
            val maintenant = System.currentTimeMillis()
            if (!noter(cle) { s -> s.copy(remarques = (s.remarques + Remarque(UUID.randomUUID().toString(), net, maintenant)).takeLast(REMARQUES)) }) return@launch
            reprendreLePoint(cle)
        }
    }

    /** « Retirer » une remarque : le point se refait sans elle, si elle avait compté. */
    fun retirer(cle: String, remarque: Remarque) {
        viewModelScope.launch {
            if (!noter(cle) { s -> s.copy(remarques = s.remarques.filterNot { it.id == remarque.id }) }) return@launch
            annonce = Annonce.RemarqueRetiree(cle, remarque)
            // Comme pour une réponse, le temps d'« Annuler » passe avant de refaire le point.
            if (preferences.annonceFaite && suivi[cle]?.prete == true) suite(cle, point = true)
        }
    }

    private fun reprendreLePoint(cle: String) {
        // Le tout premier envoi passe par l'annonce de « Faire le point », et rien ne part pour une tâche sans lien.
        if (cleIa && preferences.annonceFaite && suivi[cle]?.prete == true) suite(cle, point = true, attendre = false) else annonce = Annonce.RemarqueNotee
    }

    /** « Joindre à ce mail » : les fichiers cochés sont joints au brouillon, à la place de ceux d'avant. */
    fun joindre(cle: String, brouillon: String, pieces: List<PieceJointe>) {
        if (pieces.sumOf { it.taille } > Assistant.JOINTES_MAX) { annonce = Annonce.MailTropLourd; return }
        viewModelScope.launch { changerPieces(cle, brouillon) { pieces } }
    }

    fun detacher(cle: String, brouillon: String, piece: PieceJointe) {
        viewModelScope.launch { changerPieces(cle, brouillon) { it - piece } }
    }

    private suspend fun changerPieces(cle: String, brouillon: String, changement: (List<PieceJointe>) -> List<PieceJointe>) = noter(cle) { s ->
        val actuel = s.avis?.brouillons?.firstOrNull { it.id == brouillon }?.takeIf { it.depose == 0L } ?: return@noter s
        s.copy(avis = s.avis.avecBrouillon(actuel.copy(pieces = changement(actuel.pieces))))
    }

    /** Un fichier du téléphone pour un mail : il est rangé dans la tâche, sur le Nextcloud, puis joint au brouillon. */
    private suspend fun joindreRange(cle: String, brouillon: String, nom: String, document: Document) {
        val piece = PieceJointe(Lecture.duDossier(nom), nom, document.type, document.octets.size.toLong())
        val deja = suivi[cle]?.avis?.brouillons?.firstOrNull { it.id == brouillon }?.pieces.orEmpty()
        if (deja.sumOf { it.taille } + piece.taille > Assistant.JOINTES_MAX) annonce = Annonce.MailTropLourd else changerPieces(cle, brouillon) { it + piece }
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
                is Depot.SansPiece -> annonce = Annonce.SansPiece(issue.nom)
                Depot.TropLourd -> annonce = Annonce.MailTropLourd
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
            is Annonce.RemarqueRetiree -> {
                suites.remove(geste.tache)?.cancel()
                enPoint = enPoint - geste.tache
                viewModelScope.launch {
                    if (!noter(geste.tache) { s -> s.copy(remarques = (s.remarques + geste.remarque).sortedBy { it.quand }) }) return@launch
                    if (!geste.remarque.prise) reprendreLePoint(geste.tache)
                }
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
        retenirLesPannes()
        jauger()
        enRecherche = enRecherche - cle
        recharger()
    }

    /** Écrit un changement dans le suivi d'une tâche. Faux, et le bandeau le dit, si le téléphone n'a pas pu le garder. */
    private suspend fun noter(cle: String, changement: (Suivi) -> Suivi): Boolean {
        val nouveau = withContext(fond) { suivis().changer(cle, changement) }
        if (nouveau == null) { annonce = Annonce.Echec(Raison.TELEPHONE); return false }
        suivi = suivi + (cle to nouveau)
        jauger()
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

    /**
     * Lit puis range un fichier que l'utilisateur vient de choisir ou de partager depuis une autre app.
     * Avec un [brouillon], le fichier lui est aussi joint.
     */
    fun importer(cle: String, uri: Uri, brouillon: String? = null) {
        if (travail != null) return
        travail = ""
        viewModelScope.launch {
            when (val lu = withContext(fond) { lecteur(uri) }) {
                is Lu.Pret -> deposer(cle, lu.document, brouillon)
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
    fun rangerLaPhoto(cle: String, fichier: File, brouillon: String? = null) {
        if (travail != null) return
        travail = fichier.name
        viewModelScope.launch {
            val photo = withContext(fond) { Importer.photoPrise(fichier) }
            if (photo != null) deposer(cle, photo, brouillon) else annonce = Annonce.Echec(Raison.ILLISIBLE)
            travail = null
        }
    }

    private suspend fun deposer(cle: String, document: Document, brouillon: String? = null) {
        val tache = taches?.firstOrNull { it.cle == cle } ?: return
        travail = document.nom
        if (document.octets.size > Enquete.TAILLE_MAX) { annonce = Annonce.Echec(Raison.TROP_GROS); return }
        when (val resultat = withContext(fond) { enquete().ranger(tache, document.nom, document.octets, document.type) }) {
            is Resultat.Reussi -> {
                suivi = withContext(fond) { suivis().tous() }
                annonce = Annonce.Range(resultat.valeur.first)
                if (brouillon != null) joindreRange(cle, brouillon, resultat.valeur.second, document)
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
        /** La longueur d'une remarque, et leur nombre par tâche : elles partent à chaque point. */
        const val REMARQUE_MAX = 500
        private const val REMARQUES = 20
        /** Dans le cache de l'app : le fichier que le lecteur du téléphone est en train de montrer. */
        const val DOSSIER_OUVERTS = "ouverts"
    }
}
