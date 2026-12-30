package io.github.auborddulit.magnumpa

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.ClientClaude
import io.github.auborddulit.magnumpa.ia.Consignes
import io.github.auborddulit.magnumpa.ia.PanneIa
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Ce que l'écran « Clé Claude » doit dire sous le champ. */
sealed interface SouciCle {
    /** Rien n'est écrit dans le champ. */
    data object Vide : SouciCle
    /** Le téléphone n'a pas pu garder la clé. */
    data object Enregistrement : SouciCle
    data class Refus(val panne: PanneIa) : SouciCle
}

/**
 * La clé de l'API Claude et les consignes de l'utilisateur. La clé est saisie ici, chiffrée dans le
 * coffre, et ne revient jamais à l'écran (règle 8).
 */
class IaViewModel(
    application: Application,
    private val coffre: CoffreFort,
    /** Essaie une clé sans rien dépenser. Null si elle marche. */
    private val tester: (String) -> PanneIa?,
    private val fond: CoroutineDispatcher,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) : this(application, CoffreFort(application), ClientClaude()::tester, Dispatchers.IO)

    /** Prévient que la clé a changé. */
    var surChangement: () -> Unit = {}

    var enregistree by mutableStateOf(coffre.lire(CoffreFort.CLE_IA) != null)
        private set
    var saisie by mutableStateOf("")
        private set
    var enCours by mutableStateOf(false)
        private set
    var souci: SouciCle? by mutableStateOf(null)
        private set
    /** Vrai juste après un enregistrement réussi, jusqu'à ce que le bandeau l'ait dit. */
    var reussite by mutableStateOf(false)
        private set
    /** Vrai juste après « Effacer la clé », jusqu'à ce que le bandeau l'ait dit. */
    var effacee by mutableStateOf(false)
        private set

    /** Les consignes de l'utilisateur, ou null tant qu'il garde celles d'origine. */
    var consignes: String? by mutableStateOf(coffre.lire(CoffreFort.CONSIGNES))
        private set
    /** Vrai juste après un changement des consignes, jusqu'à ce que le bandeau l'ait dit. */
    var consignesDites by mutableStateOf(false)
        private set
    var consignesRatees by mutableStateOf(false)
        private set

    /** À l'ouverture de l'écran : le champ repart de zéro. */
    fun ouvrir() {
        if (enCours) return
        saisie = ""
        souci = null
    }

    fun ecrire(texte: String) {
        if (enCours) return
        // Une clé collée arrive souvent avec un espace ou un retour à la ligne autour.
        saisie = texte.trim().take(LONGUEUR)
        souci = null
    }

    /** La clé n'est gardée que si Anthropic l'accepte. Le test ne coûte rien et n'envoie aucune donnée. */
    fun enregistrerEtTester() {
        if (enCours) return
        val cle = saisie
        if (cle.isEmpty()) { souci = SouciCle.Vide; return }
        enCours = true
        souci = null
        viewModelScope.launch {
            val panne = withContext(fond) { tester(cle) }
            when {
                panne != null -> souci = SouciCle.Refus(panne)
                !withContext(fond) { coffre.ecrire(CoffreFort.CLE_IA, cle) } -> souci = SouciCle.Enregistrement
                else -> {
                    enregistree = true
                    saisie = ""
                    reussite = true
                    surChangement()
                }
            }
            enCours = false
        }
    }

    fun reussiteDite() { reussite = false }

    /** Retire la clé du téléphone. Les points déjà faits restent ; plus rien ne part vers Claude. */
    fun effacer() {
        if (enCours) return
        coffre.effacer(CoffreFort.CLE_IA)
        enregistree = false
        saisie = ""
        souci = null
        effacee = true
        surChangement()
    }

    fun effacementDit() { effacee = false }

    /** Garde les consignes de l'utilisateur. Un texte vide, ou celui d'origine, revient aux consignes d'origine. */
    fun garderLesConsignes(texte: String, origine: String) {
        val net = texte.trim().take(Consignes.MAX)
        val fait = if (net.isEmpty() || net == origine.trim()) coffre.effacer(CoffreFort.CONSIGNES) else coffre.ecrire(CoffreFort.CONSIGNES, net)
        if (!fait) { consignesRatees = true; return }
        consignes = coffre.lire(CoffreFort.CONSIGNES)
        consignesDites = true
    }

    fun consignesDitesFait() { consignesDites = false; consignesRatees = false }

    private companion object {
        /** Bien plus long qu'une vraie clé : de quoi refuser un texte collé par erreur. */
        const val LONGUEUR = 300
    }
}
