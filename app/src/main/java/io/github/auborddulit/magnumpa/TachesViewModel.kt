package io.github.auborddulit.magnumpa

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.taches.Bilan
import io.github.auborddulit.magnumpa.taches.Stock
import io.github.auborddulit.magnumpa.taches.Tache
import io.github.auborddulit.magnumpa.taches.Tournee
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Les tâches de la liste suivie, telles que l'accueil les montre. */
class TachesViewModel(
    application: Application,
    private val stock: () -> Stock,
    private val tournee: () -> Tournee,
    private val fond: CoroutineDispatcher,
) : AndroidViewModel(application) {

    /** Celui qu'Android utilise ; l'autre sert aux essais. */
    constructor(application: Application) : this(
        application,
        { Stock.duTelephone(application) },
        { Tournee(CoffreFort(application), Stock.duTelephone(application)) },
        Dispatchers.IO,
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
    /** Le nombre de tâches que « Faire le point » vient de relire, jusqu'à ce que le bandeau l'ait dit. */
    var relues: Int? by mutableStateOf(null)
        private set

    private var charge = false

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
        passer(annoncer = false)
    }

    fun bandeauDit() { relues = null }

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
            when (val bilan = withContext(fond) { tournee().relire() }) {
                Bilan.PasPret -> { taches = null; luLe = 0; panne = null }
                is Bilan.Lu -> {
                    taches = bilan.taches
                    luLe = bilan.quand
                    panne = null
                    if (annoncer) relues = bilan.taches.size
                }
                is Bilan.Rate -> panne = bilan.panne
            }
            enCours = false
        }
    }
}
