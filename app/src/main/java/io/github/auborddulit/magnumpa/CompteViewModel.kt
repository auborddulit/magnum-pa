package io.github.auborddulit.magnumpa

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Accord
import io.github.auborddulit.magnumpa.nextcloud.Adresse
import io.github.auborddulit.magnumpa.nextcloud.Attente
import io.github.auborddulit.magnumpa.nextcloud.Compte
import io.github.auborddulit.magnumpa.nextcloud.ConnexionNavigateur
import io.github.auborddulit.magnumpa.nextcloud.ListeDistante
import io.github.auborddulit.magnumpa.nextcloud.Nextcloud
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.nextcloud.Resultat
import io.github.auborddulit.magnumpa.taches.Stock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ce qui est écrit dans l'écran Compte. Le mot de passe enregistré n'y revient jamais. */
data class Formulaire(val adresse: String = "", val identifiant: String = "", val motDePasse: String = "")

/** Ce qui ne va pas dans un champ, ou dans le rangement sur le téléphone. */
enum class Champs {
    ADRESSE, ADRESSE_NON_CHIFFREE, IDENTIFIANT, MOT_DE_PASSE, MOT_DE_PASSE_A_RETAPER, ENREGISTREMENT,
    /** Le téléphone n'a aucun navigateur pour ouvrir la page de connexion. */
    SANS_NAVIGATEUR,
}

/** Ce que l'écran doit dire sous les champs : un champ à corriger, ou une panne du Nextcloud. */
sealed interface Souci {
    data class Saisie(val champ: Champs) : Souci
    data class Serveur(val panne: Panne) : Souci
}

/** Le compte Nextcloud et la liste de tâches suivie. */
class CompteViewModel(
    application: Application,
    private val coffre: CoffreFort,
    private val stock: () -> Stock,
    /** Cherche les listes du compte ; le second réglage dit s'il faut aussi compter leurs tâches. */
    private val chercher: (Compte, Boolean) -> Resultat<List<ListeDistante>>,
    private val fond: CoroutineDispatcher,
    /** La connexion par le navigateur : demander une page de connexion, puis demander si l'accord est donné. */
    private val commencer: (String) -> Resultat<Attente>,
    private val demander: (Attente) -> Accord,
    private val maintenant: () -> Long = System::currentTimeMillis,
    /** L'attente entre deux demandes au guichet. */
    private val pause: suspend (Long) -> Unit = { delay(it) },
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) : this(application, ConnexionNavigateur())

    private constructor(application: Application, navigateur: ConnexionNavigateur) : this(
        application, CoffreFort(application), { Stock.duTelephone(application) },
        Nextcloud()::listes, Dispatchers.IO, navigateur::commencer, navigateur::demander,
    )

    private var enregistre: Compte? by mutableStateOf(coffre.lire(CoffreFort.COMPTE)?.let(Compte::depuisTexte))

    /** Prévient que le compte ou la liste a changé : les tâches affichées ne sont plus les bonnes. */
    var surChangement: () -> Unit = {}

    /** Le serveur du compte enregistré (« cloud.exemple.fr »), ou null s'il n'y en a pas. */
    val serveur: String? get() = enregistre?.serveur

    /** La liste suivie, ou null si elle reste à choisir. */
    var liste: ListeDistante? by mutableStateOf(coffre.lire(CoffreFort.LISTE)?.let(ListeDistante::depuisTexte))
        private set

    var formulaire by mutableStateOf(depuisEnregistre())
        private set
    var enCours by mutableStateOf(false)
        private set
    var souci: Souci? by mutableStateOf(null)
        private set
    /** Vrai juste après un essai réussi, jusqu'à ce que le bandeau l'ait dit. */
    var reussite by mutableStateOf(false)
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

    /**
     * La connexion par le navigateur en cours, ou null. Elle est gardée (chiffrée) le temps de
     * l'attente : si Android ferme l'app pendant que l'utilisateur est dans le navigateur, elle reprend.
     */
    var attente: Attente? by mutableStateOf(
        coffre.lire(CoffreFort.CONNEXION)?.let(Attente::depuisTexte)?.takeIf { enregistre == null && it.fin > maintenant() },
    )
        private set
    /** La page à ouvrir dans le navigateur, tout de suite ; null une fois que c'est fait. */
    var aOuvrir: String? by mutableStateOf(null)
        private set
    /** Vrai juste après « Tester la connexion » réussi, jusqu'à ce que le bandeau l'ait dit. */
    var testReussi by mutableStateOf(false)
        private set
    /** Prévient que l'accord donné dans le navigateur vient d'être traité : l'app peut revenir devant. */
    var surAccord: () -> Unit = {}

    private var guet: Job? = null
    private var regarde = false

    init {
        // L'adresse revient dans son champ, au cas où l'utilisateur abandonne l'attente.
        attente?.let { formulaire = Formulaire(adresse = it.adresse.removePrefix("https://")) }
        if (attente != null) guetter() else if (coffre.empreinte(CoffreFort.CONNEXION) != null) coffre.effacer(CoffreFort.CONNEXION)
    }

    /** À l'ouverture de l'écran : on repart de ce qui est enregistré. */
    fun ouvrir() {
        if (enCours || attente != null) return
        formulaire = depuisEnregistre()
        souci = null
        reussite = false
    }

    fun modifier(nouveau: Formulaire) {
        if (enCours) return
        formulaire = nouveau
        souci = null
    }

    fun reussiteDite() { reussite = false }

    fun choixDit() { choisie = null }

    fun enregistrerEtTester() {
        if (enCours || attente != null) return
        val compte = verifier() ?: return
        enCours = true
        souci = null
        viewModelScope.launch {
            essayer(compte)
            enCours = false
        }
    }

    /** Essaie [compte] sur le Nextcloud ; s'il marche, l'enregistre. Sinon rien n'est enregistré, et [souci] dit pourquoi. */
    private suspend fun essayer(compte: Compte) {
        val ancien = enregistre
        val autre = ancien != null && (ancien.adresse != compte.adresse || ancien.identifiant != compte.identifiant)
        // Une fois la liste choisie, essayer le compte n'ouvre aucune autre liste (règle 3).
        val aChoisir = liste == null || autre
        when (val resultat = withContext(fond) { chercher(compte, aChoisir) }) {
            is Resultat.Rate -> souci = Souci.Serveur(resultat.panne)
            is Resultat.Reussi -> {
                val garde = withContext(fond) {
                    coffre.ecrire(CoffreFort.COMPTE, compte.versTexte()).also { if (it && autre) oublierLaListe() }
                }
                if (garde) {
                    if (autre) liste = null
                    enregistre = compte
                    formulaire = depuisEnregistre()
                    listes = resultat.valeur.takeIf { aChoisir }
                    panneListes = null
                    reussite = true
                    surChangement()
                } else {
                    souci = Souci.Saisie(Champs.ENREGISTREMENT)
                }
            }
        }
    }

    /** Vrai si l'adresse écrite se lit ; sinon [souci] dit quoi corriger. Sert avant d'ouvrir la connexion manuelle. */
    fun adresseBonne(): Boolean {
        if (enCours || attente != null) return false
        souci = null
        return adresseVerifiee() != null
    }

    /**
     * « Se connecter » : demande au Nextcloud une page de connexion, à ouvrir dans le navigateur.
     * Seule l'adresse part ; aucun identifiant ni mot de passe n'est écrit dans l'app.
     */
    fun connecter() {
        if (enCours || attente != null) return
        souci = null
        val adresse = adresseVerifiee() ?: return
        enCours = true
        viewModelScope.launch {
            when (val resultat = withContext(fond) { commencer(adresse) }) {
                is Resultat.Rate -> souci = Souci.Serveur(resultat.panne)
                is Resultat.Reussi -> {
                    val nouvelle = resultat.valeur
                    if (withContext(fond) { coffre.ecrire(CoffreFort.CONNEXION, nouvelle.versTexte()) }) {
                        attente = nouvelle
                        aOuvrir = nouvelle.page
                        guetter()
                    } else {
                        souci = Souci.Saisie(Champs.ENREGISTREMENT)
                    }
                }
            }
            enCours = false
        }
    }

    fun navigateurOuvert() { aOuvrir = null }

    /** Le téléphone n'a aucun navigateur : la connexion commencée ne peut pas aboutir. */
    fun sansNavigateur() {
        finir(Souci.Saisie(Champs.SANS_NAVIGATEUR))
    }

    fun rouvrir() { aOuvrir = attente?.page }

    /** La flèche de retour, pendant l'attente : on arrête d'attendre. Rien n'a été enregistré. */
    fun abandonner() {
        if (attente != null) finir(null)
    }

    /** Au retour dans l'app : demande tout de suite si l'accord est donné, sans attendre la prochaine demande. */
    fun regarder() {
        if (attente == null || regarde) return
        viewModelScope.launch { voir() }
    }

    fun testDit() { testReussi = false }

    /** « Tester la connexion » : relit le compte enregistré, sans ouvrir aucune liste. Rien n'est modifié. */
    fun tester() {
        val compte = enregistre ?: return
        if (enCours) return
        enCours = true
        souci = null
        viewModelScope.launch {
            when (val resultat = withContext(fond) { chercher(compte, false) }) {
                is Resultat.Rate -> souci = Souci.Serveur(resultat.panne)
                is Resultat.Reussi -> testReussi = true
            }
            enCours = false
        }
    }

    private fun guetter() {
        guet?.cancel()
        guet = viewModelScope.launch {
            while (attente != null) {
                pause(INTERVALLE)
                voir()
            }
        }
    }

    /** Une demande au guichet. Tant que l'accord n'est pas donné, l'attente continue. */
    private suspend fun voir() {
        val encore = attente ?: return
        if (regarde) return
        regarde = true
        try {
            if (maintenant() >= encore.fin) return finir(Souci.Serveur(Panne.ACCORD_TROP_TARD))
            val accord = withContext(fond) { demander(encore) }
            // Abandonnée pendant la demande : la réponse ne sert plus.
            if (attente !== encore) return
            when (accord) {
                Accord.EnAttente -> Unit
                // Une coupure passagère n'arrête pas l'attente : l'utilisateur est peut-être encore dans le navigateur.
                is Accord.Rate -> if (accord.panne !in PASSAGERES) finir(Souci.Serveur(accord.panne))
                is Accord.Donne -> {
                    enCours = true
                    essayer(accord.compte)
                    enCours = false
                    finir(souci)
                    surAccord()
                }
            }
        } finally {
            regarde = false
        }
    }

    /** Fin de la connexion par le navigateur, réussie ou non : plus rien n'est gardé de la demande. */
    private fun finir(dit: Souci?) {
        attente = null
        aOuvrir = null
        souci = dit
        val guetteur = guet
        guet = null
        viewModelScope.launch {
            withContext(fond) { coffre.effacer(CoffreFort.CONNEXION) }
            guetteur?.cancel()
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

    /** Efface du téléphone le compte, la liste choisie et les tâches gardées. Le Nextcloud ne change pas. */
    fun oublier() {
        if (enCours || attente != null) return
        enCours = true
        viewModelScope.launch {
            withContext(fond) { coffre.effacer(CoffreFort.COMPTE); oublierLaListe() }
            enregistre = null
            liste = null
            listes = null
            panneListes = null
            formulaire = Formulaire()
            souci = null
            enCours = false
            surChangement()
        }
    }

    private fun oublierLaListe() {
        coffre.effacer(CoffreFort.LISTE)
        coffre.effacer(CoffreFort.REPERE)
        stock().vider()
    }

    /** L'adresse écrite, mise au net (« https://cloud.exemple.fr »), ou null (et [souci] rempli) si elle ne se lit pas. */
    private fun adresseVerifiee(): String? = when (val adresse = Compte.adresseNette(formulaire.adresse)) {
        is Adresse.Bonne -> adresse.valeur
        Adresse.NonChiffree -> null.also { souci = Souci.Saisie(Champs.ADRESSE_NON_CHIFFREE) }
        Adresse.Illisible -> null.also { souci = Souci.Saisie(Champs.ADRESSE) }
    }

    /** Le compte à essayer, ou null (et [souci] rempli) si un champ ne va pas. */
    private fun verifier(): Compte? {
        val f = formulaire
        val adresse = Compte.adresseNette(f.adresse)
        val identifiant = f.identifiant.trim()
        val ancien = enregistre
        // L'ancien mot de passe ne part jamais vers un autre serveur ou pour un autre compte.
        val meme = ancien != null && adresse is Adresse.Bonne && ancien.adresse == adresse.valeur && ancien.identifiant == identifiant
        // Un mot de passe d'application collé arrive souvent avec un blanc au bout.
        val motDePasse = f.motDePasse.trim().ifEmpty { if (meme) ancien.motDePasse else "" }
        val champ = when {
            adresse is Adresse.NonChiffree -> Champs.ADRESSE_NON_CHIFFREE
            adresse !is Adresse.Bonne -> Champs.ADRESSE
            identifiant.isEmpty() -> Champs.IDENTIFIANT
            motDePasse.isEmpty() -> if (ancien != null) Champs.MOT_DE_PASSE_A_RETAPER else Champs.MOT_DE_PASSE
            else -> return Compte(adresse.valeur, identifiant, motDePasse)
        }
        souci = Souci.Saisie(champ)
        return null
    }

    private fun depuisEnregistre(): Formulaire = enregistre?.let { Formulaire(adresse = it.serveur, identifiant = it.identifiant) } ?: Formulaire()

    /** L'identifiant du compte enregistré, pour l'afficher. */
    val identifiant: String? get() = enregistre?.identifiant

    private companion object {
        /** Entre deux demandes au guichet. */
        const val INTERVALLE = 3_000L
        /** Les pannes qui passent toutes seules : on redemandera. */
        val PASSAGERES = setOf(Panne.SANS_RESEAU, Panne.SERVEUR_MUET, Panne.SERVEUR_INTROUVABLE, Panne.SERVEUR_OCCUPE)
    }
}
