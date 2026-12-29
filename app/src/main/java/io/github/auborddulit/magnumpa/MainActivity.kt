package io.github.auborddulit.magnumpa

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.auborddulit.kit.KitTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Langue.habiller(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = Preferences(this)
        setContent { AppMagnumPA(preferences) }
    }
}

private enum class Ecran { ACCUEIL, REGLAGES, COMPTE, LISTE, TACHE, A_PROPOS }

@Composable
internal fun AppMagnumPA(preferences: Preferences, compte: CompteViewModel = viewModel(), taches: TachesViewModel = viewModel()) {
    val activite = LocalActivity.current
    val contexte = LocalContext.current
    val textes = LocalResources.current
    SideEffect { compte.surChangement = taches::changement }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { taches.ouverture() }

    var theme by remember { mutableStateOf(preferences.theme) }
    var accent by remember { mutableStateOf(preferences.accent) }
    var langue by remember { mutableStateOf(Langue.actuelle(contexte)) }
    // Les écrans ouverts, du premier au dernier : le retour enlève le dernier.
    var pile by rememberSaveable { mutableStateOf(listOf(Ecran.ACCUEIL)) }
    var ouverte by rememberSaveable { mutableStateOf<String?>(null) }
    fun aller(ecran: Ecran) { pile = pile + ecran }
    fun retour() { if (pile.size > 1) pile = pile.dropLast(1) }
    fun versCompte() { compte.ouvrir(); aller(Ecran.COMPTE) }

    // Un seul bandeau pour toute l'app : il reste lisible quand l'écran change sous lui.
    val bandeau = remember { SnackbarHostState() }
    val portee = rememberCoroutineScope()
    fun dire(texte: String) {
        portee.launch {
            bandeau.currentSnackbarData?.dismiss()
            bandeau.showSnackbar(texte)
        }
    }
    LaunchedEffect(compte.reussite) {
        if (!compte.reussite) return@LaunchedEffect
        compte.reussiteDite()
        // Le compte marche : on passe au choix de la liste s'il reste à faire, sinon on revient d'où l'on vient.
        if (pile.last() == Ecran.COMPTE) pile = pile.dropLast(1) + if (compte.liste == null) listOf(Ecran.LISTE) else emptyList()
        dire(textes.getString(R.string.compte_reussite))
    }
    LaunchedEffect(compte.choisie) {
        val choisie = compte.choisie ?: return@LaunchedEffect
        compte.choixDit()
        if (pile.last() == Ecran.LISTE) retour()
        dire(textes.getString(R.string.liste_suivie, choisie.nom))
    }
    LaunchedEffect(taches.relues) {
        val relues = taches.relues ?: return@LaunchedEffect
        taches.bandeauDit()
        dire(if (relues == 0) textes.getString(R.string.relues_aucune) else textes.getQuantityString(R.plurals.relues, relues, relues))
    }

    KitTheme(mode = theme, accent = accent) {
        // Le retour du téléphone fait la même chose que la flèche.
        BackHandler(enabled = pile.size > 1) { retour() }
        when (pile.last()) {
            Ecran.ACCUEIL -> EcranAccueil(
                modele = taches, connecte = compte.serveur != null, liste = compte.liste?.nom, bandeau = bandeau,
                onReglages = { aller(Ecran.REGLAGES) }, onCompte = ::versCompte, onListe = { aller(Ecran.LISTE) },
                onTache = { ouverte = it.cle; aller(Ecran.TACHE) },
            )
            Ecran.REGLAGES -> EcranReglages(
                serveur = compte.serveur, liste = compte.liste?.nom, bandeau = bandeau,
                onCompte = ::versCompte, onListe = { aller(Ecran.LISTE) },
                theme = theme, onTheme = { theme = it; preferences.theme = it },
                accent = accent, onAccent = { accent = it; preferences.accent = it },
                langue = langue, onLangue = { code -> langue = code; activite?.let { Langue.choisir(it, code) } },
                onAPropos = { aller(Ecran.A_PROPOS) }, onRetour = ::retour,
            )
            Ecran.COMPTE -> EcranCompte(compte, bandeau, onRetour = ::retour)
            Ecran.LISTE -> EcranListe(compte, bandeau, onRetour = ::retour)
            Ecran.TACHE -> {
                val tache = taches.taches?.firstOrNull { it.cle == ouverte }
                // La tâche n'est plus dans la liste (cochée ou supprimée ailleurs) : retour à l'accueil.
                if (tache == null) LaunchedEffect(Unit) { retour() } else EcranTache(tache, compte.liste?.nom.orEmpty(), onRetour = ::retour)
            }
            Ecran.A_PROPOS -> EcranAPropos(compte.serveur, onRetour = ::retour)
        }
    }
}
