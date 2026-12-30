package io.github.auborddulit.magnumpa

import android.content.Context
import java.time.LocalTime
import io.github.auborddulit.magnumpa.passage.Rappel
import io.github.auborddulit.magnumpa.passage.Passages
import io.github.auborddulit.kit.Kit
import androidx.compose.ui.unit.dp
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.core.content.IntentCompat
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.liens.Regles
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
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

    /** Le PDF ou la photo qu'une autre app vient de partager, tant qu'il n'est pas rangé. */
    private var partage by mutableStateOf<Uri?>(null)
    private var source by mutableStateOf<String?>(null)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Langue.habiller(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val preferences = Preferences(this)
        compte.surAccord = ::revenirDevant
        // Après une rotation, le partage déjà traité ne doit pas revenir.
        if (savedInstanceState == null) accueillir(intent)
        // Les passages automatiques sont confiés à Android : on s'assure qu'ils sont prévus, sans rien changer s'ils le sont déjà.
        val passages = Passages(this, preferences)
        passages.assurer()
        setContent { AppMagnumPA(preferences, compte, partage = partage, source = source, onPartageFini = { partage = null }, planifier = passages::relancer) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        accueillir(intent)
    }

    /**
     * Une autre app partage un fichier : l'app s'ouvre sur « Pour quelle tâche ? ». Seule une adresse
     * « content: » est acceptée, celle qu'Android prête le temps du partage : jamais un chemin de
     * fichier, qui pourrait désigner les fichiers de l'app elle-même.
     */
    private fun accueillir(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val adresse = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (adresse?.scheme != "content") return
        partage = adresse
        source = try {
            referrer?.host?.let { packageManager.getApplicationLabel(packageManager.getApplicationInfo(it, 0)).toString() }
        } catch (_: PackageManager.NameNotFoundException) {
            // Android ne dit pas toujours qui partage : le nom de l'app n'est alors pas affiché.
            null
        }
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

private enum class Ecran { ACCUEIL, REGLAGES, COMPTE, MANUEL, LISTE, BOITE, TACHE, CONVERSATION, A_PROPOS, ACCORD, CLE, CONSIGNES, BROUILLON, DEVIS, ACCORD_WEB, RECHERCHE }

@Composable
internal fun AppMagnumPA(
    preferences: Preferences,
    compte: CompteViewModel = viewModel(),
    taches: TachesViewModel = viewModel(),
    /** Ouvre une page dans le navigateur ; faux s'il n'y en a pas. Les essais en donnent un faux. */
    ouvrir: (Context, String) -> Boolean = ::ouvrirDansLeNavigateur,
    boite: BoiteViewModel = viewModel(),
    /** Le fichier qu'une autre app partage, et le nom de cette app s'il est connu. */
    partage: Uri? = null,
    source: String? = null,
    onPartageFini: () -> Unit = {},
    /** Confie un fichier au lecteur du téléphone ; faux s'il n'y en a pas. Les essais en donnent un faux. */
    montrer: (Context, Ouvrable) -> Boolean = Importer::ouvrir,
    apercu: (Context, Uri) -> Apercu? = Importer::apercu,
    ia: IaViewModel = viewModel(),
    /** Le rythme, le jour ou l'heure des passages a changé : Android doit les prévoir autrement. */
    planifier: () -> Unit = {},
) {
    val activite = LocalActivity.current
    val contexte = LocalContext.current
    val textes = LocalResources.current
    SideEffect {
        compte.surChangement = taches::changement
        boite.surChangement = taches::relancer
        ia.surChangement = taches::cleChangee
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { taches.ouverture() }

    var theme by remember { mutableStateOf(preferences.theme) }
    var accent by remember { mutableStateOf(preferences.accent) }
    var langue by remember { mutableStateOf(Langue.actuelle(contexte)) }
    // Les écrans ouverts, du premier au dernier : le retour enlève le dernier.
    // Une connexion par le navigateur attendait quand l'app a été fermée : on rouvre sur elle.
    var pile by rememberSaveable { mutableStateOf(listOf(Ecran.ACCUEIL) + if (compte.attente != null) listOf(Ecran.COMPTE) else emptyList()) }
    var ouverte by rememberSaveable { mutableStateOf<String?>(null) }
    var conversation by rememberSaveable { mutableStateOf<String?>(null) }
    var periode by remember { mutableStateOf(preferences.periode) }
    var brouillon by rememberSaveable { mutableStateOf<String?>(null) }
    var devis by rememberSaveable { mutableStateOf(0) }
    var modele by remember { mutableStateOf(preferences.modele) }
    var appelsParJour by remember { mutableStateOf(preferences.appelsParJour) }
    var pagesParTache by remember { mutableStateOf(preferences.pagesParTache) }
    var rechercheWeb by remember { mutableStateOf(preferences.rechercheWeb) }
    var recherchesParJour by remember { mutableStateOf(preferences.recherchesParJour) }
    var requetesParRecherche by remember { mutableStateOf(preferences.requetesParRecherche) }
    var rythme by remember { mutableStateOf(preferences.rythme) }
    var jour by remember { mutableStateOf(preferences.jour) }
    var heure by remember { mutableStateOf(preferences.heure) }
    val rappel = remember { Rappel(contexte, preferences) }
    // Android a pu retirer l'autorisation depuis : l'interrupteur dit ce qui se passera vraiment.
    var prevenir by remember { mutableStateOf(preferences.prevenir && rappel.permis()) }
    // Après le premier point, une fois : proposer de prévenir.
    var proposerDePrevenir by rememberSaveable { mutableStateOf(false) }
    fun aller(ecran: Ecran) { pile = pile + ecran }
    fun retour() {
        // Pendant l'attente du navigateur, revenir en arrière abandonne la connexion commencée.
        if (pile.last() == Ecran.COMPTE && compte.attente != null) compte.abandonner() else if (pile.size > 1) pile = pile.dropLast(1)
    }
    fun versCompte() { compte.ouvrir(); aller(Ecran.COMPTE) }
    fun versBoite() { boite.ouvrir(); aller(Ecran.BOITE) }
    // Sans clé encore, on dit d'abord ce qui sortira du téléphone ; avec une clé, on va droit à son écran.
    /** « Chercher sur le Web » : la première fois, et tant que la recherche est coupée, l'accord d'abord. */
    fun versRecherche() { aller(if (rechercheWeb) Ecran.RECHERCHE else Ecran.ACCORD_WEB) }
    fun versCle() { ia.ouvrir(); aller(if (ia.enregistree) Ecran.CLE else Ecran.ACCORD) }

    // Un seul bandeau pour toute l'app : il reste lisible quand l'écran change sous lui.
    val bandeau = remember { SnackbarHostState() }
    val portee = rememberCoroutineScope()
    fun dire(texte: String, action: String? = null, surAction: () -> Unit = {}) {
        portee.launch {
            bandeau.currentSnackbarData?.dismiss()
            // Un bandeau qui se défait (« Annuler ») ou qui explique une panne reste plus longtemps.
            val long = action != null || texte.length > 60
            val suite = bandeau.showSnackbar(texte, actionLabel = action, duration = if (long) SnackbarDuration.Long else SnackbarDuration.Short)
            if (suite == SnackbarResult.ActionPerformed) surAction()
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
    LaunchedEffect(taches.enCours) { if (!taches.enCours) boite.rafraichir() }
    LaunchedEffect(boite.reussite) {
        if (!boite.reussite) return@LaunchedEffect
        boite.reussiteDite()
        dire(textes.getString(R.string.boite_reussite))
    }
    LaunchedEffect(boite.souci) { if (boite.souci != null) bandeau.currentSnackbarData?.dismiss() }
    LaunchedEffect(boite.testReussi) {
        if (!boite.testReussi) return@LaunchedEffect
        boite.testDit()
        dire(textes.getString(R.string.compte_test_reussi))
    }
    LaunchedEffect(ia.reussite) {
        if (!ia.reussite) return@LaunchedEffect
        ia.reussiteDite()
        // La clé marche : retour d'où l'on vient, sans repasser par « Avant d'ajouter ta clé ».
        pile = pile.dropLastWhile { it == Ecran.CLE || it == Ecran.ACCORD }
        dire(textes.getString(R.string.cle_reussite))
    }
    LaunchedEffect(ia.souci) { if (ia.souci != null) bandeau.currentSnackbarData?.dismiss() }
    LaunchedEffect(ia.effacee) {
        if (!ia.effacee) return@LaunchedEffect
        ia.effacementDit()
        if (pile.last() == Ecran.CLE) retour()
        dire(textes.getString(R.string.cle_effacee))
    }
    LaunchedEffect(ia.consignesDites, ia.consignesRatees) {
        if (!ia.consignesDites && !ia.consignesRatees) return@LaunchedEffect
        val rate = ia.consignesRatees
        ia.consignesDitesFait()
        if (!rate && pile.last() == Ecran.CONSIGNES) retour()
        dire(textes.getString(if (rate) R.string.pb_stockage_texte else R.string.consignes_enregistrees))
    }
    fun noterPrevenir(oui: Boolean) { prevenir = oui; preferences.prevenir = oui }
    val autorisation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accordee ->
        noterPrevenir(accordee && rappel.permis())
        if (!prevenir) dire(textes.getString(R.string.notifs_bloquees))
    }
    /** « Me prévenir » : Android demande son accord à l'utilisateur la première fois. */
    fun vouloirPrevenir(oui: Boolean) {
        when {
            !oui -> noterPrevenir(false)
            rappel.permis() -> noterPrevenir(true)
            Build.VERSION.SDK_INT >= 33 && contexte.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                autorisation.launch(Manifest.permission.POST_NOTIFICATIONS)
            // Les notifications sont coupées dans les réglages du téléphone : l'app ne peut pas les rouvrir.
            else -> dire(textes.getString(R.string.notifs_bloquees))
        }
    }
    // Ce que le modèle des tâches a à dire, une fois : un geste fait, avec « Annuler », ou ce qui l'a empêché.
    LaunchedEffect(taches.annonce) {
        val annonce = taches.annonce ?: return@LaunchedEffect
        taches.annonceDite()
        val annuler = textes.getString(R.string.annuler)
        when (annonce) {
            is Annonce.Relues -> {
                val lues = if (annonce.taches == 0) textes.getString(R.string.relues_aucune) else textes.getQuantityString(R.plurals.relues, annonce.taches, annonce.taches)
                val mails = annonce.mails
                dire(
                    when {
                        mails == null || annonce.taches == 0 -> lues
                        mails == 0 -> textes.getString(R.string.relues_sans_mail, lues)
                        else -> textes.getString(R.string.relues_et, lues, textes.getQuantityString(R.plurals.mails_lies, mails, mails))
                    },
                )
            }
            is Annonce.Relie -> dire(
                if (annonce.web) textes.getString(R.string.dit_rattache_web, annonce.lien.texte) else textes.getString(
                    when (annonce.lien) {
                        is Lien.Contact -> R.string.dit_contact
                        is Lien.Domaine -> R.string.dit_domaine
                        is Lien.Mot -> R.string.dit_mot
                    },
                ),
                annuler,
            ) { taches.annuler(annonce) }
            is Annonce.Trouves -> {
                // Les contacts trouvés sont sur l'écran de la tâche : on y revient.
                if (pile.last() == Ecran.RECHERCHE) retour()
                dire(textes.getQuantityString(R.plurals.dit_trouves, annonce.contacts, annonce.contacts))
            }
            is Annonce.Delie -> dire(textes.getString(R.string.dit_retire), annuler) { taches.annuler(annonce) }
            is Annonce.Ecartee -> dire(textes.getString(R.string.dit_ecartee), annuler) { taches.annuler(annonce) }
            is Annonce.Range -> dire(textes.getString(R.string.dit_range, Fichiers.DOSSIER, annonce.dossier))
            is Annonce.Echec -> dire(
                textes.getString(
                    when (annonce.raison) {
                        Raison.TROP_GROS -> R.string.echec_trop_gros
                        Raison.DISPARU -> R.string.echec_disparu
                        Raison.SANS_LECTEUR -> R.string.echec_sans_lecteur
                        Raison.TELEPHONE -> R.string.pb_stockage_texte
                        Raison.ILLISIBLE -> R.string.echec_illisible
                        Raison.SANS_APPAREIL_PHOTO -> R.string.echec_sans_appareil_photo
                    },
                ),
            )
            Annonce.Occupe -> dire(textes.getString(R.string.dit_occupe))
            is Annonce.Points -> {
                // Le premier point est fait : c'est le moment de dire que je repasserai, et de proposer de prévenir.
                if (annonce.faits > 0 && !preferences.prevenirPropose && !prevenir && rythme != Rythme.MAIN) proposerDePrevenir = true
                dire(if (annonce.faits == 0) textes.getString(R.string.points_aucun) else textes.getQuantityString(R.plurals.points_faits, annonce.faits, annonce.faits))
            }
            is Annonce.Repondu -> dire(textes.getString(R.string.dit_reponse, annonce.reponse.let { if (it.length > 30) it.take(29) + "…" else it }), annuler) { taches.annuler(annonce) }
            is Annonce.Accepte -> dire(textes.getString(R.string.dit_accepte), annuler) { taches.annuler(annonce) }
            is Annonce.Copie -> dire(textes.getString(R.string.dit_copie), annuler) { taches.annuler(annonce) }
            is Annonce.Retouche -> dire(textes.getString(R.string.dit_retouche, annonce.libelle), annuler) { taches.annuler(annonce) }
            is Annonce.Depose -> {
                // Le dépôt a pu retenir le dossier des brouillons, que les réglages affichent.
                boite.rafraichir()
                dire(textes.getString(if (annonce.encore) R.string.dit_depose_encore else R.string.dit_depose, annonce.dossier, annonce.boite))
            }
            // Sur l'écran du brouillon, l'encadré le dit déjà, avec « Réessayer ».
            is Annonce.EchecDepot -> if (annonce.panne == null) dire(textes.getString(R.string.depot_refuse)) else if (pile.last() != Ecran.BROUILLON) {
                dire(textes.getString(R.string.depot_rate) + ". " + textes.getString(textes(annonce.panne).second) + " " + textes.getString(R.string.depot_rien_ecrit))
            }
            is Annonce.EchecIa -> dire(textes.getString(textes(annonce.panne).first) + ". " + textes.getString(textes(annonce.panne).second))
            is Annonce.EchecNextcloud -> dire(textes.getString(textes(annonce.panne).second, compte.liste?.nom.orEmpty()))
            is Annonce.EchecBoite -> dire(textes.getString(textes(annonce.panne).second))
        }
    }
    // Le fichier est prêt : le lecteur du téléphone l'ouvre, par-dessus l'app.
    LaunchedEffect(taches.aMontrer) {
        val pret = taches.aMontrer ?: return@LaunchedEffect
        if (montrer(activite ?: contexte, pret)) taches.montre() else taches.sansLecteur()
    }

    KitTheme(mode = theme, accent = accent) {
        // Le retour du téléphone fait la même chose que la flèche.
        BackHandler(enabled = pile.size > 1 || partage != null) { if (partage != null) onPartageFini() else retour() }
        if (partage != null) {
            // Un fichier arrive d'une autre app : cet écran passe devant tout le reste, le temps de choisir sa tâche.
            val vu = remember(partage) { apercu(contexte, partage) }
            EcranPartage(
                taches, vu, source, pret = compte.serveur != null && compte.liste != null, bandeau = bandeau,
                onTache = { tache ->
                    taches.importer(tache.cle, partage)
                    // Retour sur la tâche : le fichier y apparaît, et le bandeau dit où il est rangé.
                    ouverte = tache.cle
                    pile = listOf(Ecran.ACCUEIL, Ecran.TACHE)
                    onPartageFini()
                },
                onFermer = onPartageFini,
            )
            return@KitTheme
        }
        when (pile.last()) {
            Ecran.ACCUEIL -> EcranAccueil(
                modele = taches, connecte = compte.serveur != null, liste = compte.liste?.nom, boite = boite.adresse != null, bandeau = bandeau,
                onReglages = { aller(Ecran.REGLAGES) }, onCompte = ::versCompte, onListe = { aller(Ecran.LISTE) }, onBoite = ::versBoite,
                onTache = { ouverte = it.cle; aller(Ecran.TACHE) }, onCle = ::versCle,
                onBrouillon = { tache, b -> ouverte = tache.cle; brouillon = b.id; aller(Ecran.BROUILLON) },
                prochain = prochainPassage(contexte, rythme, jour, heure),
            )
            Ecran.REGLAGES -> EcranReglages(
                serveur = compte.serveur, liste = compte.liste?.nom, bandeau = bandeau,
                boite = boite.adresse, brouillons = boite.brouillons.nom,
                periode = periode, onPeriode = { if (it != periode) { periode = it; preferences.periode = it; taches.relancer() } },
                onCompte = ::versCompte, onListe = { aller(Ecran.LISTE) }, onBoite = ::versBoite,
                theme = theme, onTheme = { theme = it; preferences.theme = it },
                accent = accent, onAccent = { accent = it; preferences.accent = it },
                langue = langue, onLangue = { code -> langue = code; activite?.let { Langue.choisir(it, code) } },
                onAPropos = { aller(Ecran.A_PROPOS) }, onRetour = ::retour,
                web = ReglagesWeb(
                    rechercheWeb, recherchesParJour, requetesParRecherche, taches.recherches,
                    // L'allumer demande d'abord de lire ce qui sortira du téléphone ; la couper est immédiat.
                    onActif = { if (it) aller(Ecran.ACCORD_WEB) else { rechercheWeb = false; preferences.rechercheWeb = false } },
                    onParJour = { recherchesParJour = it; preferences.recherchesParJour = it },
                    onRequetes = { requetesParRecherche = it; preferences.requetesParRecherche = it },
                ),
                passages = ReglagesPassages(
                    rythme, jour, heure, prevenir,
                    onRythme = { if (it != rythme) { rythme = it; preferences.rythme = it; planifier() } },
                    onJour = { if (it != jour) { jour = it; preferences.jour = it; planifier() } },
                    onHeure = { if (it != heure) { heure = it; preferences.heure = it; planifier() } },
                    onPrevenir = ::vouloirPrevenir,
                ),
                ia = ReglagesIa(
                    cle = ia.enregistree, modele = modele, consignesPerso = ia.consignes != null,
                    modeTest = taches.modeTest, appelsParJour = appelsParJour, pagesParTache = pagesParTache, appels = taches.appels,
                    onCle = ::versCle, onModele = { modele = it; preferences.modele = it }, onConsignes = { aller(Ecran.CONSIGNES) },
                    onModeTest = taches::changerDeMode,
                    onAppels = { appelsParJour = it; preferences.appelsParJour = it },
                    onPages = { pagesParTache = it; preferences.pagesParTache = it },
                ),
            )
            Ecran.COMPTE -> EcranCompte(compte, bandeau, onManuel = { aller(Ecran.MANUEL) }, onRetour = ::retour)
            Ecran.MANUEL -> EcranManuel(compte, bandeau, onRetour = ::retour)
            Ecran.LISTE -> EcranListe(compte, bandeau, onRetour = ::retour)
            Ecran.BOITE -> EcranBoite(boite, bandeau, onRetour = ::retour)
            Ecran.TACHE -> {
                val tache = taches.taches?.firstOrNull { it.cle == ouverte }
                // La tâche n'est plus dans la liste (cochée ou supprimée ailleurs) : retour à l'accueil.
                if (tache == null) LaunchedEffect(Unit) { retour() } else EcranTache(
                    taches, tache, boite = boite.adresse != null, periode = periode, bandeau = bandeau,
                    onRetour = ::retour, onBoite = ::versBoite, onConversation = { conversation = it.cle; aller(Ecran.CONVERSATION) },
                    onBrouillon = { brouillon = it.id; aller(Ecran.BROUILLON) }, onDevis = { devis = it; aller(Ecran.DEVIS) }, pages = pagesParTache,
                    onChercher = ::versRecherche,
                    // L'app n'ouvre aucune page elle-même : c'est le navigateur du téléphone qui la montre, au toucher.
                    onSource = { page -> if (!ouvrir(activite ?: contexte, page)) dire(textes.getString(R.string.pb_sans_navigateur)) },
                )
            }
            Ecran.ACCORD -> EcranAccord(appelsParJour, onContinuer = { pile = pile.dropLast(1) + Ecran.CLE }, onRetour = ::retour)
            Ecran.ACCORD_WEB -> EcranAccordWeb(
                recherchesParJour,
                onContinuer = {
                    rechercheWeb = true
                    preferences.rechercheWeb = true
                    // Depuis une tâche, on enchaîne sur la demande ; depuis les réglages, on y revient.
                    pile = pile.dropLast(1).let { if (it.last() == Ecran.TACHE) it + Ecran.RECHERCHE else it }
                },
                onRetour = ::retour,
            )
            Ecran.RECHERCHE -> {
                val tache = taches.taches?.firstOrNull { it.cle == ouverte }
                if (tache == null || !rechercheWeb) LaunchedEffect(Unit) { retour() } else EcranRecherche(taches, tache, recherchesParJour, bandeau, onRetour = ::retour)
            }
            Ecran.CLE -> EcranCle(ia, bandeau, onRetour = ::retour)
            Ecran.CONSIGNES -> EcranConsignes(ia, bandeau, onRetour = ::retour)
            Ecran.BROUILLON -> {
                val cle = ouverte
                val montre = taches.suivi[cle]?.avis?.brouillons?.firstOrNull { it.id == brouillon }
                // Le brouillon n'existe plus (un nouveau point l'a remplacé) : retour à l'écran d'avant.
                if (cle == null || montre == null) LaunchedEffect(Unit) { retour() } else EcranBrouillon(taches, cle, montre, boite.adresse != null, bandeau, onRetour = ::retour)
            }
            Ecran.DEVIS -> {
                val tache = taches.taches?.firstOrNull { it.cle == ouverte }
                val suivi = taches.suivi[ouverte]
                val montre = suivi?.avis?.devis?.getOrNull(devis)
                if (tache == null || suivi == null || montre == null) LaunchedEffect(Unit) { retour() } else {
                    // « Ouvrir le PDF » : le fichier que l'IA a lu sous ce nom, dans le dossier de la tâche ou en pièce jointe.
                    val fichier = suivi.fichiers.firstOrNull { it.nom == montre.fichier }
                    val jointe = taches.mails.takeIf { taches.ouverte == ouverte }.orEmpty().firstNotNullOfOrNull { mail -> mail.pieces.firstOrNull { it.nom == montre.fichier }?.let { mail to it } }
                    val ouvrirLePdf: (() -> Unit)? = when {
                        fichier != null -> { { taches.montrer(tache.cle, fichier) } }
                        jointe != null -> { { taches.montrer(jointe.first, jointe.second) } }
                        else -> null
                    }
                    EcranDevis(montre, taches.travail != null, bandeau, ouvrirLePdf, onRetour = ::retour)
                }
            }
            Ecran.CONVERSATION -> {
                val mails = taches.mails.takeIf { taches.ouverte == ouverte }.orEmpty()
                val montree = remember(mails, conversation) { Regles.conversations(mails).firstOrNull { c -> c.mails.any { it.cle == conversation } } }
                // La conversation n'est plus liée à la tâche (écartée, ou lien retiré) : retour à la tâche.
                if (montree == null) LaunchedEffect(Unit) { retour() } else EcranConversation(
                    taches, montree, bandeau, onRetour = ::retour,
                    onEcarter = { ouverte?.let { taches.ecarter(it, montree) }; retour() },
                )
            }
            Ecran.A_PROPOS -> EcranAPropos(compte.serveur, boite.adresse, onRetour = ::retour, cle = ia.enregistree, web = rechercheWeb)
        }

        // Après le premier point : je repasserai tout seul, et je peux prévenir. Proposé une seule fois.
        // Maquette : maquettes/08-etape-4-b-*.png, écran 5.
        if (proposerDePrevenir) {
            val c = Kit.couleurs
            val vers = heureCourte(contexte, LocalTime.of(heure, 0))
            fun repondu(oui: Boolean) { proposerDePrevenir = false; preferences.prevenirPropose = true; if (oui) vouloirPrevenir(true) }
            AlertDialog(
                onDismissRequest = { repondu(false) },
                title = { Text(if (rythme == Rythme.JOUR) stringResource(R.string.je_repasse_jour, vers) else stringResource(R.string.je_repasse_semaine, nomDuJour(contexte, jour), vers)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.je_repasse_texte))
                        Text(stringResource(R.string.je_repasse_chiffres))
                    }
                },
                confirmButton = { TextButton(onClick = { repondu(true) }) { Text(stringResource(R.string.me_prevenir), color = c.accent) } },
                dismissButton = { TextButton(onClick = { repondu(false) }) { Text(stringResource(R.string.plus_tard), color = c.texte) } },
                containerColor = c.fondFenetre, titleContentColor = c.texte, textContentColor = c.texte,
            )
        }

        // Premier dépôt d'un brouillon, quand la boîte ne dit pas où ils vont : on le demande une fois, là où l'on est.
        // Maquette : maquettes/08-etape-4-a-*.png, écran 4.
        taches.dossierAChoisir?.let { attente ->
            Panneau(
                stringResource(R.string.ou_ranger), stringResource(R.string.ou_ranger_texte),
                attente.dossiers.map { dossier ->
                    Choix(dossier.nom, dossier.messages?.let { pluralStringResource(R.plurals.messages, it, it) }, choisi = false) { taches.deposer(attente.tache, attente.brouillon, dossier.nom) }
                },
                note = stringResource(if (attente.dossiers.isEmpty()) R.string.boite_envoyes_aucun else R.string.ou_ranger_note),
                onFermer = taches::laisserLeDossier,
            )
        }
    }
}
