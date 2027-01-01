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
import io.github.auborddulit.kit.Aide
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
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
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.PanneIa
import io.github.auborddulit.magnumpa.nextcloud.Panne
import io.github.auborddulit.magnumpa.taches.Tache
import io.github.auborddulit.kit.CadreEcran
import io.github.auborddulit.kit.EcranVide
import androidx.compose.ui.graphics.vector.rememberVectorPainter

/**
 * L'accueil : sans Nextcloud, il propose d'en ajouter un ; sinon, les tâches de la liste suivie.
 * Avec une boîte mail, celles qui n'ont aucun lien passent en haut : « À relier ».
 * Avec une clé Claude, une carte dit d'abord où on en est et s'il y a quelque chose à faire, puis les
 * tâches se rangent par état : « À toi », « Je m'en occupe », « On attend »… Aucun onglet.
 * Maquettes : maquettes/09-clarte-a-*.png, écrans 1 à 4 ; maquettes/04-etape-1-*.png, écrans 1, 6, 9 et 10 ; maquettes/06-etape-2-*.png, écrans 1 et 5 ;
 * maquettes/07-etape-3-*.png, écrans 1, 5, 6, 7 et 16.
 */
@Composable
fun EcranAccueil(
    modele: TachesViewModel, connecte: Boolean, liste: String?, boite: Boolean, bandeau: SnackbarHostState,
    onReglages: () -> Unit, onCompte: () -> Unit, onListe: () -> Unit, onBoite: () -> Unit, onTache: (Tache) -> Unit,
    /** Le Nextcloud refuse l'accès enregistré : se reconnecter au même compte. */
    onReconnecter: () -> Unit = {},
    onCle: () -> Unit = {}, onBrouillon: (Tache, Brouillon) -> Unit = { _, _ -> }, onMails: (Tache) -> Unit = onTache,
    /** « Prochain passage lundi vers 12 h. », ou null quand aucun passage n'est prévu. */
    prochain: String? = null,
) {
    // La tâche que l'on est en train de relier, depuis sa carte.
    var aRelier by rememberSaveable { mutableStateOf<String?>(null) }
    val contexte = LocalContext.current
    val taches = modele.taches
    val panne = modele.panne
    val defilement = rememberLazyListState()
    // Une panne s'affiche en haut de la liste : on y remonte, sinon elle passerait inaperçue.
    LaunchedEffect(panne) { if (panne != null) defilement.scrollToItem(0) }
    val faireLePoint: @Composable () -> Unit = {
        BoutonFlottant(stringResource(R.string.faire_le_point), onClick = modele::fairePoint, icone = KitIcones.Chercher)
    }
    CadreEcran(bandeau = bandeau, boutonFlottant = faireLePoint.takeIf { connecte && liste != null && !(modele.enCours && taches != null) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteAccueil(
                icone = painterResource(R.drawable.ic_trait),
                debutNom = stringResource(R.string.nom_debut),
                finNom = stringResource(R.string.nom_fin),
                onReglages = onReglages,
            )
            when {
                !connecte -> AuCentre {
                    EcranVide(painterResource(R.drawable.ic_trait), stringResource(R.string.accueil_vide_titre), texte = stringResource(R.string.accueil_vide_texte))
                    BoutonPrincipal(stringResource(R.string.accueil_ajouter), onCompte, Modifier.padding(top = 16.dp))
                }
                liste == null -> AuCentre {
                    EcranVide(painterResource(R.drawable.ic_trait), stringResource(R.string.accueil_sans_liste_titre), texte = stringResource(R.string.accueil_sans_liste_texte))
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
                    // Une seule carte en haut : ce que je fais, ou ce qui a raté, ou ce qui attend l'utilisateur.
                    val panneBoite = modele.panneBoite
                    val panneFichiers = modele.panneFichiers
                    val panneIa = modele.panneIa
                    val decisions = if (modele.cleIa) taches.orEmpty().flatMap { modele.decisions(it, boite) } else emptyList()
                    val travaille = taches != null && (modele.enCours || modele.enPoint.isNotEmpty())
                    if (travaille) item(key = "etat") { JeTravaille(modele, decisions.isNotEmpty()) }
                    if (panne != null && !modele.enCours) item { PanneDeLecture(modele, panne, liste, onCompte, onReconnecter, onListe) }
                    if (panne == null && !modele.enCours) {
                        if (boite && panneBoite != null) item { PanneDeBoite(modele, panneBoite, taches.orEmpty().size, onBoite) }
                        if (panneFichiers != null) item { PanneDeFichiers(modele, panneFichiers, onReconnecter) }
                        if (panneIa != null && !travaille) item { PanneDeLAssistant(modele, panneIa, onCle, onReglages) }
                        val calme = !travaille && (panneBoite == null || !boite) && panneFichiers == null && panneIa == null
                        if (calme && modele.cleIa && boite && !taches.isNullOrEmpty()) item(key = "etat") { OuOnEnEst(modele, taches, decisions.size, prochain) }
                    }
                    if (panne == null && modele.modeTest) item { Aide(stringResource(R.string.mode_test_ligne), Modifier.padding(horizontal = 10.dp)) }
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
                                EcranVide(rememberVectorPainter(KitIcones.Fait), stringResource(R.string.liste_vide_titre, liste), texte = stringResource(R.string.liste_vide_texte))
                            }
                        }
                        return@LazyColumn
                    }
                    if (modele.cleIa) {
                        // Avec l'assistant : une seule liste, rangée par état. Ce qui attend l'utilisateur vient d'abord.
                        if (decisions.isNotEmpty()) {
                            item(key = "s:toi") { TitreSection(stringResource(R.string.a_toi_combien, decisions.size), Modifier.padding(top = 0.dp)) }
                            items(decisions, key = { it.cle }) { decision ->
                                val tache = decision.tache
                                CarteDe(decision, tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }, modele, boite, { onTache(tache) }, onLire = { onBrouillon(tache, it) }, onRelier = { aRelier = tache.cle }, onVoirLesMails = { onMails(tache) })
                            }
                        }
                        val parEtat = taches.groupBy { modele.etat(it, boite) }
                        for ((etat, titre) in listOf(
                            Etat.JE_M_EN_OCCUPE to R.string.je_men_occupe_combien, Etat.PAS_A_JOUR to R.string.pas_a_jour_combien,
                            Etat.ON_ATTEND to R.string.on_attend_combien, Etat.A_SUIVRE to R.string.a_suivre_combien, Etat.SEMBLE_TERMINEE to R.string.semble_terminee_combien,
                        )) {
                            val siennes = parEtat[etat].orEmpty().let { liste -> if (etat == Etat.JE_M_EN_OCCUPE) liste.sortedBy { modele.enAttente.indexOf(it.cle) } else liste }
                            if (siennes.isEmpty()) continue
                            item(key = "s:$etat") { TitreSection(stringResource(titre, siennes.size), Modifier.padding(top = 8.dp)) }
                            items(siennes, key = { it.cle }) { tache -> LigneTache(tache, etat, modele) { onTache(tache) } }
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
                            val titre = tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }
                            CarteDe(Decision.Relier(tache), titre, modele, true, { onTache(tache) }, onLire = {}, onRelier = { aRelier = tache.cle })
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

/** « Je travaille… » : ce que je suis en train de faire, et ce que l'utilisateur peut déjà faire. */
@Composable
private fun JeTravaille(modele: TachesViewModel, aToi: Boolean) {
    val avancement = modele.avancement
    val quoi = stringResource(
        when {
            !modele.enCours -> R.string.travail_suite
            modele.phase == Phase.TACHES -> R.string.point_en_cours
            modele.phase == Phase.MAILS -> R.string.travail_mails
            else -> R.string.travail_points
        },
    )
    CarteEtat(Ton.DOUX, null, stringResource(R.string.je_travaille), if (avancement != null) stringResource(R.string.travail_ou, quoi, avancement.first, avancement.second) else quoi) {
        if (avancement != null) Avancement(avancement.first, avancement.second)
        if (aToi) Text(stringResource(R.string.travail_a_toi), style = MaterialTheme.typography.bodySmall, color = Kit.couleurs.texteAccentDoux, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Quand rien ne tourne et que rien n'a raté : « 2 choses à faire », ou « Rien à faire pour toi ». */
@Composable
private fun OuOnEnEst(modele: TachesViewModel, taches: List<Tache>, decisions: Int, prochain: String?) {
    val contexte = LocalContext.current
    val fini = stringResource(R.string.jai_fini, quandLu(contexte, modele.luLe))
    val etats = taches.map { modele.etat(it, true) }
    when {
        decisions > 0 -> CarteEtat(
            Ton.PLEIN, Traits.Personne, pluralStringResource(R.plurals.choses_a_faire, decisions, decisions),
            if (Etat.ON_ATTEND in etats) fini + " " + stringResource(R.string.le_reste_attend) else fini,
        )
        // Des tâches reliées n'ont pas encore de point : c'est « Faire le point » qui le lance, la première fois avec un accord.
        etats.any { it == Etat.PAS_A_JOUR } -> CarteEtat(Ton.DOUX, KitIcones.Chercher, stringResource(R.string.pret_a_faire_le_point), stringResource(R.string.pret_a_faire_le_point_texte))
        else -> CarteEtat(Ton.DOUX, KitIcones.Fait, stringResource(R.string.rien_a_faire), listOfNotNull(fini, prochain).joinToString(" "))
    }
}

/** La carte d'une décision, sur l'accueil comme sur l'écran de sa tâche ([titre] et [onOuvrir] sont alors nuls). */
@Composable
fun CarteDe(
    decision: Decision, titre: String?, modele: TachesViewModel, boite: Boolean, onOuvrir: (() -> Unit)?,
    onLire: (Brouillon) -> Unit, onRelier: () -> Unit, onVoirLesMails: () -> Unit = { onOuvrir?.invoke() },
) {
    val contexte = LocalContext.current
    val tache = decision.tache
    when (decision) {
        is Decision.Repondre -> CarteQuestion(titre, decision.question, onOuvrir) { modele.repondre(tache.cle, decision.question.id, it) }
        is Decision.Lire -> CarteBrouillon(
            titre, decision.brouillon, onOuvrir, onLire = { onLire(decision.brouillon) },
            onCopier = { if (copier(contexte, decision.brouillon)) modele.copie(tache.cle, decision.brouillon.id) else modele.dire(Raison.TELEPHONE) },
            onDeposer = if (boite) { { modele.deposer(tache.cle, decision.brouillon.id) } } else null, occupe = modele.enDepot != null,
        )
        is Decision.Confirmer -> CarteAConfirmer(titre, decision.suivi, onOuvrir, onVoirLesMails) { modele.lireTout(tache.cle) }
        is Decision.Relier -> CarteARelier(
            titre, modele.suivi[tache.cle], cherche = modele.enCours || tache.cle in modele.enRecherche, onOuvrir = onOuvrir,
            onMot = { modele.relier(tache.cle, Lien.Mot(it)) }, onRelier = onRelier, dit = tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) },
        )
        is Decision.Faire -> {
            val remarque = stringResource(R.string.cest_fait_remarque, decision.quoi)
            CarteDecision(titre, decision.quoi, stringResource(R.string.a_faire_toi_meme), onOuvrir) {
                PetitBouton(stringResource(R.string.cest_fait), { modele.remarquer(tache.cle, remarque) })
            }
        }
        is Decision.Envoyer -> {
            val remarque = stringResource(R.string.cest_envoye_remarque, decision.brouillon.objet, decision.brouillon.destinataire)
            CarteDecision(titre, stringResource(R.string.a_envoyer), stringResource(R.string.a_envoyer_texte, decision.brouillon.dossier), onOuvrir) {
                PetitBouton(stringResource(R.string.lire), { onLire(decision.brouillon) })
                PetitBouton(stringResource(R.string.cest_envoye), { modele.remarquer(tache.cle, remarque) })
            }
        }
    }
}

/** Une tâche qui ne demande rien : son titre, et en une ligne ce que je fais, ce qu'on attend ou ce qui a raté. Toute la carte se touche. */
@Composable
private fun LigneTache(tache: Tache, etat: Etat, modele: TachesViewModel, onClick: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val suivi = modele.suivi[tache.cle]
    val avis = suivi?.avis
    val enCours = tache.cle in modele.enPoint || tache.cle in modele.enRecherche || modele.enAttente.firstOrNull() == tache.cle
    Carte(Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick), interieur = PaddingValues(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp), espacement = 0.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }, style = MaterialTheme.typography.titleMedium, color = c.texte)
                Text(
                    when (etat) {
                        Etat.JE_M_EN_OCCUPE -> stringResource(
                            when {
                                tache.cle in modele.enPoint && suivi?.aReprendre == true -> R.string.je_reprends
                                tache.cle in modele.enPoint -> R.string.je_prepare_la_suite
                                enCours -> R.string.je_lis_ses_mails
                                modele.enAttente.getOrNull(1) == tache.cle -> R.string.cest_la_suivante
                                else -> R.string.juste_apres
                            },
                        )
                        Etat.PAS_A_JOUR -> {
                            val rate = modele.rates[tache.cle]
                            val quoi = stringResource(
                                when {
                                    tache.cle in modele.nonLues -> R.string.mails_pas_lus
                                    rate != null -> textes(rate).first
                                    suivi?.aReprendre == true -> R.string.remarque_attend
                                    avis != null -> R.string.a_bouge
                                    else -> R.string.point_a_faire
                                },
                            ).trimEnd('.') + "."
                            if (avis != null) quoi + " " + stringResource(R.string.dernier_point, jourRecent(contexte, avis.quand)) else quoi
                        }
                        Etat.ON_ATTEND -> avis?.attente.orEmpty()
                        Etat.SEMBLE_TERMINEE -> avis?.point.orEmpty() + " " + stringResource(R.string.coche_la)
                        else -> avis?.let { it.prochaine.ifBlank { it.point } }.orEmpty()
                    },
                    style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
                tache.echeance?.let { echeance ->
                    val (texte, retard) = echeanceCourte(contexte, echeance)
                    if (retard) PastilleRetard(texte, Modifier.padding(top = 6.dp)) else Pastille(texte, Modifier.padding(top = 6.dp))
                }
            }
            when {
                etat == Etat.JE_M_EN_OCCUPE && enCours -> Tourne(20.dp)
                else -> Icon(
                    when (etat) { Etat.JE_M_EN_OCCUPE -> Traits.Horloge; Etat.PAS_A_JOUR -> Traits.Alerte; else -> KitIcones.Chevron },
                    null, Modifier.size(22.dp), tint = c.texteAttenue,
                )
            }
        }
    }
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
fun CarteARelier(titre: String?, suivi: Suivi?, cherche: Boolean, onOuvrir: (() -> Unit)?, onMot: (String) -> Unit, onRelier: () -> Unit, dit: String) {
    val c = Kit.couleurs
    val mots = suivi?.mots.orEmpty().filter { it.mails > 0 }
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .then(if (onOuvrir != null) Modifier.clickable(role = Role.Button, onClick = onOuvrir) else Modifier.semantics(mergeDescendants = true) {})
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (titre != null) Text(titre, style = MaterialTheme.typography.labelMedium, color = c.texteSecondaire, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.ou_chercher), style = MaterialTheme.typography.titleMedium, color = c.texte)
            Text(stringResource(if (cherche && suivi?.cherche == 0L) R.string.relier_je_regarde else R.string.aucun_lien), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            mots.forEach { mot ->
                val mails = pluralStringResource(R.plurals.mails, mot.mails, mot.mails)
                val lu = stringResource(R.string.ajouter_le_mot_dit, mot.mot, mails)
                PetitBouton(stringResource(R.string.ajouter_le_mot, mot.mot, mails), { onMot(mot.mot) }, Modifier.semantics { contentDescription = lu })
            }
            val relier = stringResource(R.string.relier)
            val lu = stringResource(R.string.relier_dit, dit)
            PetitBouton(relier, onRelier, Modifier.semantics { contentDescription = lu })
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

/** La carte d'une tâche, sans l'assistant : son titre, le début de sa note, et ce que j'ai trouvé pour elle. Toute la carte se touche. */
@Composable
private fun CarteTache(tache: Tache, suivi: Suivi?, cherche: Boolean, onClick: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    Carte(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick),
        interieur = PaddingValues(horizontal = 16.dp, vertical = 14.dp), espacement = 2.dp,
    ) {
        Text(tache.titre.ifEmpty { stringResource(R.string.tache_sans_titre) }, style = MaterialTheme.typography.titleMedium, color = c.texte)
        Text(
            // Mon bloc, à la fin de la note, n'est pas ce que l'utilisateur a écrit : il ne sert pas de résumé.
            io.github.auborddulit.magnumpa.ia.Bloc.lire(tache.note).deLUtilisateur.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: stringResource(R.string.pas_de_note),
            style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        tache.echeance?.let { echeance ->
            val (texte, retard) = echeanceCourte(contexte, echeance)
            if (retard) PastilleRetard(texte, Modifier.padding(top = 6.dp)) else Pastille(texte, Modifier.padding(top = 6.dp))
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

/**
 * La boîte mail n'a pas pu être lue : les mails liés restent ceux d'avant. Quand seules quelques
 * tâches ont raté, l'écran dit combien, et que les autres sont à jour.
 */
@Composable
private fun PanneDeBoite(modele: TachesViewModel, panne: PanneMail, taches: Int, onBoite: () -> Unit) {
    val (titre, texte) = textes(panne)
    val ratees = modele.nonLues.size
    val autres = taches - ratees
    val quoi = if (ratees == 0 || autres <= 0) stringResource(titre) + ". " + stringResource(texte) + " " + stringResource(R.string.pbm_gardes)
    else pluralStringResource(if (panne == PanneMail.RECHERCHE_REFUSEE) R.plurals.refus_pour else R.plurals.coupure_pour, ratees, ratees) + " " + pluralStringResource(R.plurals.autres_a_jour, autres, autres)
    CarteEtat(Ton.ALERTE, Traits.Alerte, stringResource(if (ratees == 0 || autres <= 0) R.string.pas_lu_tes_mails else R.string.pas_tout_lu), quoi) {
        FlowRow(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PetitBouton(stringResource(R.string.reessayer), modele::fairePoint, actif = !modele.enCours)
            PetitBouton(stringResource(R.string.voir_la_boite), onBoite)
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
