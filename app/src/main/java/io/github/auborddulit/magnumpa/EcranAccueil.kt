package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.auborddulit.magnumpa.liens.Lien
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.nextcloud.Fichiers
import io.github.auborddulit.magnumpa.taches.Suivi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.BoutonFlottant
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.base.R as KitR
import io.github.auborddulit.kit.CarteReconnexion
import io.github.auborddulit.kit.EnTeteAccueil
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.Pastille
import io.github.auborddulit.kit.TitreSection
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import io.github.auborddulit.kit.Selecteur
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.PanneIa
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.taches.Tache

/**
 * L'accueil : sans Nextcloud, il propose d'en ajouter un ; sinon, les tâches de la liste suivie.
 * Avec une boîte mail, celles qui n'ont aucun lien passent en haut : « À relier ».
 * Avec une clé Claude, il se range en deux : « À toi », une carte par décision, et « Toutes ».
 * Maquettes : maquettes/04-etape-1-*.png, écrans 1, 6, 9 et 10 ; maquettes/06-etape-2-*.png, écrans 1 et 5 ;
 * maquettes/07-etape-3-*.png, écrans 1, 5, 6, 7 et 16.
 */
@Composable
fun EcranAccueil(
    modele: TachesViewModel, connecte: Boolean, liste: String?, boite: Boolean, bandeau: SnackbarHostState,
    onReglages: () -> Unit, onCompte: () -> Unit, onListe: () -> Unit, onBoite: () -> Unit, onTache: (Tache) -> Unit,
    /** Le Nextcloud refuse l'accès enregistré : se reconnecter au même compte. */
    onReconnecter: () -> Unit = {},
    onCle: () -> Unit = {}, onBrouillon: (Tache, Brouillon) -> Unit = { _, _ -> },
    /** « Prochain passage lundi vers 12 h. », ou null quand aucun passage n'est prévu. */
    prochain: String? = null,
) {
    // La tâche que l'on est en train de relier, depuis sa carte.
    var aRelier by rememberSaveable { mutableStateOf<String?>(null) }
    var toutes by rememberSaveable { mutableStateOf(false) }
    val contexte = LocalContext.current
    val taches = modele.taches
    val panne = modele.panne
    val defilement = rememberLazyListState()
    // Une panne s'affiche en haut de la liste : on y remonte, sinon elle passerait inaperçue.
    LaunchedEffect(panne) { if (panne != null) defilement.scrollToItem(0) }
    Scaffold(
        snackbarHost = { Bandeau(bandeau) },
        floatingActionButton = {
            if (connecte && liste != null) {
                val avancement = modele.avancement
                val texte = when {
                    avancement != null -> stringResource(R.string.point_tache, avancement.first, avancement.second)
                    modele.enCours -> stringResource(R.string.point_en_cours)
                    else -> stringResource(R.string.faire_le_point)
                }
                BoutonFlottant(
                    texte, onClick = modele::fairePoint,
                    // Le bouton du kit n'a pas de nom pour le lecteur d'écran.
                    modifier = Modifier.semantics { contentDescription = texte },
                    icone = KitIcones.Chercher,
                )
            }
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteAccueil(
                icone = painterResource(R.drawable.ic_trait),
                debutNom = stringResource(R.string.nom_debut),
                finNom = stringResource(R.string.nom_fin),
                onReglages = onReglages,
            )
            when {
                !connecte -> AuCentre {
                    TitreEtTexte(stringResource(R.string.accueil_vide_titre), stringResource(R.string.accueil_vide_texte))
                    BoutonPrincipal(stringResource(R.string.accueil_ajouter), onCompte, Modifier.padding(top = 16.dp))
                }
                liste == null -> AuCentre {
                    TitreEtTexte(stringResource(R.string.accueil_sans_liste_titre), stringResource(R.string.accueil_sans_liste_texte))
                    BoutonPrincipal(stringResource(R.string.accueil_choisir), onListe, Modifier.padding(top = 16.dp))
                }
                taches == null && panne == null -> AuCentre {
                    CircularProgressIndicator(Modifier.size(40.dp), color = Kit.couleurs.accent, trackColor = Kit.couleurs.separateur)
                    Text(
                        stringResource(R.string.lecture_en_cours), style = MaterialTheme.typography.bodyMedium,
                        color = Kit.couleurs.texteSecondaire, modifier = Modifier.padding(top = 12.dp),
                    )
                }
                // La marge du bas laisse passer la dernière carte au-dessus du bouton flottant.
                else -> LazyColumn(
                    Modifier.fillMaxSize(), defilement,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (panne == null && modele.modeTest) item { ModeTest() }
                    if (panne != null) item { PanneDeLecture(modele, panne, liste, onCompte, onReconnecter, onListe) }
                    val panneBoite = modele.panneBoite
                    if (panne == null && boite && panneBoite != null) item { PanneDeBoite(modele, panneBoite, onBoite) }
                    val panneFichiers = modele.panneFichiers
                    if (panne == null && panneFichiers != null) item { PanneDeFichiers(modele, panneFichiers, onReconnecter) }
                    val panneIa = modele.panneIa
                    if (panne == null && panneIa != null) item { PanneDeLAssistant(modele, panneIa, onCle, onReglages) }
                    if (taches == null) return@LazyColumn
                    if (!boite) {
                        item {
                            Invitation(stringResource(R.string.boite_invitation), stringResource(R.string.boite_invitation_texte)) {
                                PetitBouton(stringResource(R.string.boite_ajouter), onBoite, Modifier.padding(top = 8.dp))
                            }
                        }
                    } else if (!modele.cleIa && taches.isNotEmpty()) {
                        // Une chose à la fois : la clé se propose une fois la boîte mail branchée.
                        item {
                            Invitation(stringResource(R.string.cle_invitation), stringResource(R.string.cle_invitation_texte)) {
                                PetitBouton(stringResource(R.string.cle_ajouter), onCle, Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                    if (taches.isEmpty()) {
                        item {
                            Column(Modifier.fillParentMaxHeight(0.7f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                                TitreEtTexte(stringResource(R.string.liste_vide_titre, liste), stringResource(R.string.liste_vide_texte))
                            }
                        }
                        return@LazyColumn
                    }
                    if (modele.cleIa) {
                        // Avec l'assistant : ce qui attend une décision d'un côté, toutes les tâches de l'autre.
                        val decisions = taches.flatMap { tache -> decisionsDe(tache, modele.suivi[tache.cle], boite, attend = tache.cle in modele.enPoint) }
                        item {
                            Selecteur(
                                listOf(false to stringResource(R.string.a_toi_combien, decisions.size), true to stringResource(R.string.toutes_combien, taches.size)),
                                toutes, { toutes = it },
                            )
                        }
                        if (toutes) {
                            item { TitreSection(stringResource(R.string.dernier_passage, quandLu(contexte, modele.luLe)), Modifier.padding(top = 0.dp)) }
                            items(taches, key = { it.cle }) { tache ->
                                CarteTache(
                                    tache, modele.suivi[tache.cle]?.takeIf { boite }, cherche = tache.cle in modele.enRecherche,
                                    prepare = tache.cle in modele.enPoint, rate = tache.cle in modele.rates,
                                ) { onTache(tache) }
                            }
                        } else if (decisions.isEmpty()) {
                            item {
                                Column(Modifier.fillParentMaxHeight(0.6f).fillMaxWidth(), Arrangement.Center, Alignment.CenterHorizontally) {
                                    TitreEtTexte(
                                        stringResource(R.string.rien_ne_tattend),
                                        if (modele.enPoint.isNotEmpty()) stringResource(R.string.je_prepare_la_suite) else prochain ?: stringResource(R.string.rien_ne_tattend_texte),
                                    )
                                }
                            }
                        } else {
                            items(decisions, key = { it.cle }) { decision ->
                                val tache = decision.tache
                                val titre = tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }
                                when (decision) {
                                    is Decision.Repondre -> CarteQuestion(titre, decision.question, { onTache(tache) }) { modele.repondre(tache.cle, decision.question.id, it) }
                                    is Decision.Lire -> CarteBrouillon(
                                        titre, decision.brouillon, { onTache(tache) }, onLire = { onBrouillon(tache, decision.brouillon) },
                                        onCopier = { if (copier(contexte, decision.brouillon)) modele.copie(tache.cle, decision.brouillon.id) else modele.dire(Raison.TELEPHONE) },
                                        onDeposer = if (boite) { { modele.deposer(tache.cle, decision.brouillon.id) } } else null, occupe = modele.enDepot != null,
                                    )
                                    is Decision.Confirmer -> CarteAConfirmer(titre, decision.suivi, { onTache(tache) }) { modele.lireTout(tache.cle) }
                                    is Decision.Relier -> CarteARelier(
                                        tache, modele.suivi[tache.cle], cherche = modele.enCours || tache.cle in modele.enRecherche,
                                        onOuvrir = { onTache(tache) }, onMot = { modele.relier(tache.cle, Lien.Mot(it)) }, onRelier = { aRelier = tache.cle },
                                    )
                                }
                            }
                        }
                        return@LazyColumn
                    }
                    // Sans boîte mail, il n'y a nulle part où chercher : les tâches restent en une seule liste.
                    val sansLien = if (boite) taches.filter { modele.suivi[it.cle]?.aRelier != false } else emptyList()
                    val suivies = taches - sansLien.toSet()
                    if (sansLien.isNotEmpty()) {
                        item {
                            TitreSection(
                                if (suivies.isEmpty()) stringResource(R.string.a_relier_seules, sansLien.size, quandLu(contexte, modele.luLe))
                                else stringResource(R.string.a_relier, sansLien.size),
                                Modifier.padding(top = 0.dp),
                            )
                        }
                        items(sansLien, key = { it.cle }) { tache ->
                            CarteARelier(
                                tache, modele.suivi[tache.cle], cherche = modele.enCours || tache.cle in modele.enRecherche,
                                onOuvrir = { onTache(tache) }, onMot = { modele.relier(tache.cle, Lien.Mot(it)) }, onRelier = { aRelier = tache.cle },
                            )
                        }
                    }
                    if (suivies.isNotEmpty()) {
                        item {
                            TitreSection(
                                if (boite) stringResource(R.string.suivies, suivies.size, quandLu(contexte, modele.luLe))
                                else pluralStringResource(R.plurals.taches_relues, taches.size, liste, taches.size, quandLu(contexte, modele.luLe)),
                                Modifier.padding(top = if (sansLien.isEmpty()) 0.dp else 8.dp),
                            )
                        }
                        items(suivies, key = { it.cle }) { tache ->
                            CarteTache(tache, modele.suivi[tache.cle]?.takeIf { boite }, cherche = tache.cle in modele.enRecherche) { onTache(tache) }
                        }
                    }
                }
            }
        }
    }

    val cle = aRelier
    if (cle != null && taches?.any { it.cle == cle } == true) {
        PanneauRelier(modele, cle, modele.suivi[cle] ?: Suivi(cle), boite, onFermer = { aRelier = null })
    }

    // Avant le tout premier envoi : ce qui va partir, et ce qui reste. Rien ne part sans « Continuer ».
    modele.depart?.let { depart ->
        val c = Kit.couleurs
        val combien = depart.partantes.size
        AlertDialog(
            onDismissRequest = modele::rester,
            title = { Text(pluralStringResource(R.plurals.depart_titre, combien, combien)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (combien == 1) R.string.depart_quoi_un else R.string.depart_quoi))
                    when (depart.sansLien.size) {
                        0 -> Unit
                        1 -> Text(stringResource(R.string.depart_sans_lien_une, depart.sansLien.single().ifEmpty { stringResource(R.string.tache_sans_titre) }))
                        else -> Text(stringResource(R.string.depart_sans_lien, depart.sansLien.size))
                    }
                    Text(stringResource(R.string.depart_cout))
                }
            },
            confirmButton = { TextButton(onClick = modele::partir) { Text(stringResource(R.string.continuer), color = c.accent) } },
            dismissButton = { TextButton(onClick = modele::rester) { Text(stringResource(R.string.annuler), color = c.texte) } },
            containerColor = c.fondFenetre, titleContentColor = c.texte, textContentColor = c.texte,
        )
    }
}

/** Ce qui attend l'utilisateur, une carte par décision. */
private sealed interface Decision {
    val tache: Tache
    val cle: String

    class Repondre(override val tache: Tache, val question: io.github.auborddulit.magnumpa.ia.Question) : Decision { override val cle get() = "q:${tache.cle}:${question.id}" }
    class Lire(override val tache: Tache, val brouillon: Brouillon) : Decision { override val cle get() = "b:${tache.cle}:${brouillon.id}" }
    class Confirmer(override val tache: Tache, val suivi: Suivi) : Decision { override val cle get() = "c:${tache.cle}" }
    class Relier(override val tache: Tache) : Decision { override val cle get() = "r:${tache.cle}" }
}

/** Les décisions d'une tâche, dans l'ordre où elles débloquent l'assistant. Aucune tant que son point se prépare. */
private fun decisionsDe(tache: Tache, suivi: Suivi?, boite: Boolean, attend: Boolean): List<Decision> = when {
    !boite -> emptyList()
    suivi == null || suivi.aRelier -> listOf(Decision.Relier(tache))
    attend -> emptyList()
    suivi.aConfirmer -> listOf(Decision.Confirmer(tache, suivi))
    else -> suivi.avis?.let { avis -> avis.ouvertes.map { Decision.Repondre(tache, it) } + avis.prets.map { Decision.Lire(tache, it) } }.orEmpty()
}

/** L'assistant n'a rien pu préparer : ce qui s'est passé, quoi faire, et le geste qui y mène. */
@Composable
private fun PanneDeLAssistant(modele: TachesViewModel, panne: PanneIa, onCle: () -> Unit, onReglages: () -> Unit) {
    val (titre, texte) = textes(panne)
    Encadre(stringResource(titre), stringResource(R.string.ia_rien_change, stringResource(texte)), null) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (panne) {
                PanneIa.CLE_REFUSEE -> PetitBouton(stringResource(R.string.voir_ma_cle), onCle)
                PanneIa.LIMITE_DU_JOUR, PanneIa.MODELE_INDISPONIBLE -> PetitBouton(stringResource(R.string.voir_les_reglages), onReglages)
                else -> PetitBouton(stringResource(if (modele.enCours) R.string.point_en_cours else R.string.reessayer), modele::fairePoint, actif = !modele.enCours)
            }
        }
    }
}

/**
 * La carte d'une tâche sans lien : « Où dois-je chercher ? », puis les mots de son titre que la boîte
 * connaît, à ajouter d'un geste, et « Relier… ». Le haut de la carte ouvre la tâche.
 */
@Composable
private fun CarteARelier(tache: Tache, suivi: Suivi?, cherche: Boolean, onOuvrir: () -> Unit, onMot: (String) -> Unit, onRelier: () -> Unit) {
    val c = Kit.couleurs
    val titre = tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }
    val mots = suivi?.mots.orEmpty().filter { it.mails > 0 }
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onOuvrir).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        ) {
            Text(titre, style = MaterialTheme.typography.titleMedium, color = c.texte)
            Text(
                stringResource(if (cherche && suivi?.cherche == 0L) R.string.relier_je_regarde else R.string.ou_chercher),
                style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire,
            )
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            mots.forEach { mot ->
                val mails = pluralStringResource(R.plurals.mails, mot.mails, mot.mails)
                val dit = stringResource(R.string.ajouter_le_mot_dit, mot.mot, mails)
                Puce(stringResource(R.string.ajouter_le_mot, mot.mot, mails), Modifier.semantics { contentDescription = dit }) { onMot(mot.mot) }
            }
            val relier = stringResource(R.string.relier)
            val dit = stringResource(R.string.relier_dit, titre)
            PetitBouton(relier, onRelier, Modifier.semantics { contentDescription = dit })
        }
    }
}

/** Une réponse à toucher, dans une carte : au moins 48 dp de haut, et son texte passe à la ligne s'il le faut. */
@Composable
fun Puce(texte: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Kit.couleurs
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(c.accentDoux)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texte, style = MaterialTheme.typography.labelLarge, color = c.texteAccentDoux) }
}

/**
 * La carte d'une tâche : son titre, mon dernier point (ou le début de sa note), puis en pastilles ce
 * qui l'attend, et ce que j'ai trouvé pour elle. Toute la carte se touche.
 */
@Composable
private fun CarteTache(tache: Tache, suivi: Suivi?, cherche: Boolean, prepare: Boolean = false, rate: Boolean = false, onClick: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val avis = suivi?.avis
    Carte(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick),
        interieur = PaddingValues(horizontal = 16.dp, vertical = 14.dp), espacement = 2.dp,
    ) {
        Text(tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }, style = MaterialTheme.typography.titleMedium, color = c.texte)
        Text(
            when {
                prepare -> stringResource(R.string.je_prepare_la_suite)
                avis != null -> avis.point
                // Mon bloc, à la fin de la note, n'est pas ce que l'utilisateur a écrit : il ne sert pas de résumé.
                else -> io.github.auborddulit.magnumpa.ia.Bloc.lire(tache.note).deLUtilisateur.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: stringResource(R.string.pas_de_note)
            },
            style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, maxLines = if (avis != null && !prepare) 2 else 1, overflow = TextOverflow.Ellipsis,
        )
        val questions = avis?.ouvertes?.size ?: 0
        val brouillons = avis?.prets?.size ?: 0
        if (tache.echeance != null || rate || (avis != null && (questions > 0 || brouillons > 0 || avis.devis.isNotEmpty() || avis.terminee))) {
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tache.echeance?.let { echeance ->
                    val (texte, retard) = echeanceCourte(contexte, echeance)
                    if (retard) PastilleRetard(texte) else Pastille(texte)
                }
                if (rate) PastilleRetard(stringResource(R.string.point_a_refaire))
                if (questions > 0) Pastille(pluralStringResource(R.plurals.pastille_questions, questions, questions))
                if (brouillons > 0) Pastille(pluralStringResource(R.plurals.pastille_brouillons, brouillons, brouillons))
                if (avis?.devis?.isNotEmpty() == true) Pastille(stringResource(if (avis.devis.size == 1) R.string.pastille_devis_un else R.string.pastille_devis))
                if (avis?.terminee == true) Pastille(stringResource(R.string.semble_terminee))
            }
        }
        if (suivi != null) {
            Text(
                if (cherche) stringResource(R.string.je_cherche) else trouvaille(suivi),
                style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire, modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** « 6 mails · 3 PDF ou photos », en toutes lettres : rien n'est dit par la couleur seule. */
@Composable
fun trouvaille(suivi: Suivi): String {
    val fichiers = suivi.jointes + suivi.fichiers.size
    return when {
        suivi.mails.isEmpty() && fichiers == 0 -> stringResource(R.string.rien_trouve)
        fichiers == 0 -> pluralStringResource(R.plurals.mails, suivi.mails.size, suivi.mails.size)
        suivi.mails.isEmpty() -> pluralStringResource(R.plurals.fichiers, fichiers, fichiers)
        else -> pluralStringResource(R.plurals.mails, suivi.mails.size, suivi.mails.size) + " · " + pluralStringResource(R.plurals.fichiers, fichiers, fichiers)
    }
}

/** La pastille d'un retard : au contour, dans la couleur d'alerte du kit. Le mot « En retard » y est écrit. */
@Composable
fun PastilleRetard(texte: String, modifier: Modifier = Modifier) {
    val c = Kit.couleurs
    Text(
        texte, style = MaterialTheme.typography.labelMedium, color = c.erreur,
        modifier = modifier.border(1.dp, c.erreur, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Rappelle que l'app ne touche à rien : à cette étape, elle ne fait que lire. */
@Composable
private fun ModeTest() {
    val c = Kit.couleurs
    Text(
        stringResource(R.string.mode_test_ligne), style = MaterialTheme.typography.labelLarge, color = c.texteAccentDoux,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.accentDoux).padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/** La dernière lecture a raté : ce qui s'est passé, quoi faire, et ce qui reste affiché. */
@Composable
private fun PanneDeLecture(modele: TachesViewModel, panne: Panne, liste: String, onCompte: () -> Unit, onReconnecter: () -> Unit, onListe: () -> Unit) {
    val (titre, texte) = textesAccueil(panne)
    val contexte = LocalContext.current
    val reste = if (modele.taches != null && modele.luLe > 0) stringResource(R.string.panne_gardees, quandLu(contexte, modele.luLe)) else stringResource(R.string.panne_rien_lu)
    if (panne == Panne.IDENTIFIANTS_REFUSES) {
        // La carte du kit : se reconnecter ne fait rien perdre.
        CarteReconnexion(onReconnecter, sousTitre = reste)
        return
    }
    Encadre(stringResource(titre), stringResource(texte, liste), reste) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (panne) {
                Panne.LISTE_INTROUVABLE -> PetitBouton(stringResource(R.string.panne_autre_liste), onListe)
                else -> {
                    PetitBouton(stringResource(if (modele.enCours) R.string.point_en_cours else R.string.reessayer), modele::fairePoint, actif = !modele.enCours)
                    if (panne == Panne.PAS_UN_NEXTCLOUD) PetitBouton(stringResource(R.string.panne_voir_compte), onCompte)
                }
            }
        }
    }
}

/** La boîte mail n'a pas pu être lue : les mails liés restent ceux d'avant. */
@Composable
private fun PanneDeBoite(modele: TachesViewModel, panne: PanneMail, onBoite: () -> Unit) {
    val (titre, texte) = textes(panne)
    Encadre(stringResource(R.string.pbm_devant, stringResource(titre)), stringResource(texte), stringResource(R.string.pbm_gardes)) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PetitBouton(stringResource(if (modele.enCours) R.string.point_en_cours else R.string.reessayer), modele::fairePoint, actif = !modele.enCours)
            if (panne == PanneMail.IDENTIFIANTS_REFUSES || panne == PanneMail.CERTIFICAT_REFUSE) PetitBouton(stringResource(R.string.pbm_voir_boite), onBoite)
        }
    }
}

/** Les tâches sont lues, mais pas le dossier des PDF : ceux déjà vus restent affichés. */
@Composable
private fun PanneDeFichiers(modele: TachesViewModel, panne: Panne, onReconnecter: () -> Unit) {
    val (_, texte) = textes(panne)
    Encadre(stringResource(R.string.pbf_titre), stringResource(texte, Fichiers.DOSSIER), stringResource(R.string.pbf_gardes)) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PetitBouton(stringResource(if (modele.enCours) R.string.point_en_cours else R.string.reessayer), modele::fairePoint, actif = !modele.enCours)
            if (panne == Panne.IDENTIFIANTS_REFUSES) PetitBouton(stringResource(KitR.string.kit_connexion_se_reconnecter), onReconnecter)
        }
    }
}

@Composable
private fun AuCentre(contenu: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = contenu,
    )
}

@Composable
private fun TitreEtTexte(titre: String, texte: String) {
    val c = Kit.couleurs
    Text(titre, style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize * 1.125f), color = c.texte, textAlign = TextAlign.Center)
    Text(
        texte, style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp, start = 16.dp, end = 16.dp),
    )
}
