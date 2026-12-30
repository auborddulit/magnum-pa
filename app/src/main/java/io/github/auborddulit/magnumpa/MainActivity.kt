package io.github.auborddulit.magnumpa

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
    private val compte: CompteViewModel by viewModels()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Langue.habiller(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = Preferences(this)
        compte.surAccord = ::revenirDevant
        setContent { AppMagnumPA(preferences, compte) }
    }

    override fun onDestroy() {
        compte.surAccord = {}
        super.onDestroy()
    }

    /**
     * L'accord vient d'être donné dans le navigateur, qui est encore devant : l'app repasse devant.
     * Android peut refuser ce retour d'office ; l'utilisateur ferme alors le navigateur lui-même,
     * et trouve l'app déjà connectée.
     */
    private fun revenirDevant() {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        try {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        } catch (_: RuntimeException) {
            // Refusé : rien de grave, l'app est connectée quand même.
        }
    }
}

private enum class Ecran { ACCUEIL, REGLAGES, COMPTE, MANUEL, LISTE, TACHE, A_PROPOS }

@Composable
internal fun AppMagnumPA(
    preferences: Preferences,
    compte: CompteViewModel = viewModel(),
    taches: TachesViewModel = viewModel(),
    /** Ouvre une page dans le navigateur ; faux s'il n'y en a pas. Les essais en donnent un faux. */
    ouvrir: (Context, String) -> Boolean = ::ouvrirDansLeNavigateur,
) {
    val activite = LocalActivity.current
    val contexte = LocalContext.current
    val textes = LocalResources.current
    SideEffect { compte.surChangement = taches::changement }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { taches.ouverture() }

    var theme by remember { mutableStateOf(preferences.theme) }
    var accent by remember { mutableStateOf(preferences.accent) }
    var langue by remember { mutableStateOf(Langue.actuelle(contexte)) }
    // Les écrans ouverts, du premier au dernier : le retour enlève le dernier.
    // Une connexion par le navigateur attendait quand l'app a été fermée : on rouvre sur elle.
    var pile by rememberSaveable { mutableStateOf(listOf(Ecran.ACCUEIL) + if (compte.attente != null) listOf(Ecran.COMPTE) else emptyList()) }
    var ouverte by rememberSaveable { mutableStateOf<String?>(null) }
    fun aller(ecran: Ecran) { pile = pile + ecran }
    fun retour() {
        // Pendant l'attente du navigateur, revenir en arrière abandonne la connexion commencée.
        if (pile.last() == Ecran.COMPTE && compte.attente != null) compte.abandonner() else if (pile.size > 1) pile = pile.dropLast(1)
    }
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
        if (pile.last() == Ecran.COMPTE || pile.last() == Ecran.MANUEL) {
            pile = pile.dropLastWhile { it == Ecran.COMPTE || it == Ecran.MANUEL } + if (compte.liste == null) listOf(Ecran.LISTE) else emptyList()
        }
        dire(textes.getString(R.string.compte_reussite))
    }
    // Un souci s'affiche : le bandeau d'avant (« Connexion réussie ») ne doit pas le contredire.
    LaunchedEffect(compte.souci) { if (compte.souci != null) bandeau.currentSnackbarData?.dismiss() }
    LaunchedEffect(compte.testReussi) {
        if (!compte.testReussi) return@LaunchedEffect
        compte.testDit()
        dire(textes.getString(R.string.compte_test_reussi))
    }
    // La page de connexion s'ouvre dans le navigateur, par-dessus l'app.
    LaunchedEffect(compte.aOuvrir) {
        val page = compte.aOuvrir ?: return@LaunchedEffect
        if (ouvrir(activite ?: contexte, page)) compte.navigateurOuvert() else compte.sansNavigateur()
    }
    // De retour du navigateur : on regarde tout de suite si l'accord est donné.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { compte.regarder() }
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
            Ecran.COMPTE -> EcranCompte(compte, bandeau, onManuel = { aller(Ecran.MANUEL) }, onRetour = ::retour)
            Ecran.MANUEL -> EcranManuel(compte, bandeau, onRetour = ::retour)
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
