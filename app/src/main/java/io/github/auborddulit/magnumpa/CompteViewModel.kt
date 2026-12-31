package io.github.auborddulit.magnumpa

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.kit.EtatConnexion
import io.github.auborddulit.kit.nextcloud.Identifiants
import io.github.auborddulit.kit.nextcloud.PiloteConnexion
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.Connexion
import io.github.auborddulit.magnumpa.nextcloud.ListeDistante
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import io.github.auborddulit.magnumpa.nextcloud.versCompte
import io.github.auborddulit.magnumpa.taches.Stock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Le compte Nextcloud et la liste de tâches suivie. */
class CompteViewModel(
    application: Application,
    private val coffre: CoffreFort,
    private val stock: () -> Stock,
    /** Cherche les listes du compte ; le second réglage dit s'il faut aussi compter leurs tâches. */
    private val chercher: (Compte, Boolean) -> Resultat<List<ListeDistante>>,
    private val fond: CoroutineDispatcher,
    /** La connexion au serveur : celle du kit, donnée telle quelle à son écran. */
    val pilote: PiloteConnexion,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) : this(
        application, CoffreFort(application), { Stock.duTelephone(application) },
        Nextcloud()::listes, Dispatchers.IO, Connexion.duTelephone(application),
    )

    private var enregistre: Compte? by mutableStateOf(pilote.compte?.versCompte())

    /** Prévient que le compte ou la liste a changé : les tâches affichées ne sont plus les bonnes. */
    var surChangement: () -> Unit = {}

    /** Le serveur du compte enregistré (« cloud.exemple.fr »), ou null s'il n'y en a pas. */
    val serveur: String? get() = enregistre?.serveur

    /** L'identifiant du compte enregistré, pour l'afficher. */
    val identifiant: String? get() = enregistre?.identifiant

    /** Vrai pendant une connexion : l'app interroge le serveur, ou attend le navigateur. */
    val seConnecte: Boolean get() = pilote.etat.value !is EtatConnexion.Saisie

    /** La liste suivie, ou null si elle reste à choisir. */
    var liste: ListeDistante? by mutableStateOf(listeGardee())
        private set
    var enCours by mutableStateOf(false)
        private set
    /** Vrai juste après une connexion réussie, jusqu'à ce que le bandeau l'ait dit. */
    var reussite by mutableStateOf(false)
        private set
    /** Vrai si le téléphone n'a pas pu garder le compte, jusqu'à ce que le bandeau l'ait dit. */
    var pasGarde by mutableStateOf(false)
        private set

    /** Les listes de tâches trouvées sur le Nextcloud, ou null tant qu'elles n'ont pas été cherchées. */
    var listes: List<ListeDistante>? by mutableStateOf(null)
        private set
    var recherche by mutableStateOf(false)
        private set
    var panneListes: Panne? by mutableStateOf(null)
        private set
    /** La liste qui vient d'être choisie, jusqu'à ce que le bandeau l'ait dit. */
    var choisie: ListeDistante? by mutableStateOf(null)
        private set

    init {
        viewModelScope.launch { pilote.comptes.collect { suivre(it.firstOrNull()) } }
    }

    fun reussiteDite() { reussite = false }

    fun pasGardeDit() { pasGarde = false }

    fun choixDit() { choisie = null }

    /** Le kit vient de connecter, de reconnecter ou d'oublier un compte. */
    private fun suivre(identifiants: Identifiants?) {
        val nouveau = identifiants?.versCompte()
        if (nouveau == enregistre) return
        if (nouveau != null && coffre.empreinte(CoffreFort.COMPTE) == null) {
            // Rien n'a pu être écrit : les passages automatiques ne verraient jamais ce compte.
            pasGarde = true
            pilote.deconnecter(identifiants)
            return
        }
        enregistre = nouveau
        liste = listeGardee()
        listes = null
        panneListes = null
        reussite = nouveau != null
        surChangement()
    }

    /** Le Nextcloud refuse l'accès enregistré : on se reconnecte au même compte. Rien n'est effacé. */
    fun reconnecter() {
        enregistre?.let { pilote.demarrer(it.adresse) }
    }

    /**
     * Oublie le compte, la liste choisie et les tâches gardées. Le kit demande ensuite au Nextcloud
     * de retirer l'accès de l'app ; tâches et fichiers n'y changent pas.
     */
    fun deconnecter() {
        if (enCours) return
        enCours = true
        viewModelScope.launch {
            pilote.annuler()
            withContext(fond) { Connexion.oublierLaListe(coffre, stock()) }
            pilote.compte?.let(pilote::deconnecter)
            enCours = false
        }
    }

    /** Cherche les listes de tâches. [encore] : même si elles sont déjà connues. */
    fun chercherLesListes(encore: Boolean = false) {
        val compte = enregistre ?: return
        if (recherche || (listes != null && !encore)) return
        recherche = true
        panneListes = null
        viewModelScope.launch {
            when (val resultat = withContext(fond) { chercher(compte, true) }) {
                is Resultat.Reussi -> listes = resultat.valeur
                is Resultat.Rate -> panneListes = resultat.panne
            }
            recherche = false
        }
    }

    /** Suit [nouvelle] à partir de maintenant. Les tâches gardées d'une autre liste sont oubliées. */
    fun choisir(nouvelle: ListeDistante) {
        if (enCours) return
        val meme = liste?.adresse == nouvelle.adresse
        enCours = true
        viewModelScope.launch {
            val garde = withContext(fond) {
                coffre.ecrire(CoffreFort.LISTE, nouvelle.versTexte()).also { if (it && !meme) { coffre.effacer(CoffreFort.REPERE); stock().vider() } }
            }
            enCours = false
            if (garde) {
                liste = nouvelle.copy(aFaire = null)
                choisie = nouvelle
                surChangement()
            } else {
                panneListes = Panne.STOCKAGE
            }
        }
    }

    private fun listeGardee(): ListeDistante? = coffre.lire(CoffreFort.LISTE)?.let(ListeDistante::depuisTexte)
}
