package io.github.auborddulit.magnumpa

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.BoutonSecondaire
import io.github.auborddulit.kit.CadreEcran
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.Devis
import io.github.auborddulit.magnumpa.ia.Lecture
import io.github.auborddulit.magnumpa.ia.PieceJointe

/** Met le texte d'un brouillon dans le presse-papiers du téléphone. Faux si le téléphone refuse. */
fun copier(contexte: Context, brouillon: Brouillon): Boolean = try {
    contexte.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(brouillon.objet, brouillon.texte)) != null
} catch (_: RuntimeException) {
    false
}

/**
 * Un brouillon, à lire en entier : à qui, l'objet, le texte avec ses repères [À COMPLÉTER], les
 * retouches à toucher, les fichiers à joindre, puis « Déposer ». L'app n'envoie rien.
 * [boite] : une boîte mail est réglée ; sans elle, il ne reste que « Copier le texte ».
 * Maquettes : maquettes/09-clarte-c-*.png, écran 12 ; maquettes/09-clarte-d-*.png, écrans 13 à 16.
 */
@Composable
fun EcranBrouillon(modele: TachesViewModel, tache: String, brouillon: Brouillon, boite: Boolean, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    var joindre by rememberSaveable { mutableStateOf(false) }
    val ajout = rememberAjout(modele, tache, brouillon.id)
    // Les pièces jointes des mails de la tâche se joignent aussi : elles sont relues sur le téléphone.
    LaunchedEffect(tache) { modele.ouvrir(tache) }
    val enDepot = modele.enDepot != null
    val enCours = modele.enRetouche != null || enDepot || modele.travail != null
    val rate = modele.depotsRates[brouillon.id]
    val depose = brouillon.depose > 0
    val copier = { if (copier(contexte, brouillon)) modele.copie(tache, brouillon.id) else modele.dire(Raison.TELEPHONE) }
    val libre = stringResource(R.string.retouche_libre)
    CadreEcran(
        bandeau = bandeau,
        barreDuBas = {
            if (modele.cleIa) BarreDeSaisie(
                stringResource(R.string.dis_moi_quoi_changer), stringResource(R.string.retouche_compte), emptyList(), DEMANDE_MAX,
                stringResource(R.string.reecrire), { modele.retoucher(tache, brouillon.id, it, libre) }, actif = !enCours,
            )
        },
    ) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(titreDe(brouillon), onRetour)
            if (enCours) {
                val dit = stringResource(if (enDepot) R.string.depot_en_cours else if (modele.enRetouche != null) R.string.retouche_en_cours else R.string.travail_en_cours)
                LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = c.accent, trackColor = c.separateur)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                val combien = brouillon.pieces.size
                if (depose) {
                    // Où il est, et ce qu'il reste à faire : l'envoyer soi-même.
                    val quand = quandLu(contexte, brouillon.depose).let { if (it.startsWith("à ") || it.startsWith("at ")) stringResource(R.string.depose_aujourdhui, it) else it }
                    Invitation(
                        if (combien == 0) stringResource(R.string.depose_titre) else pluralStringResource(R.plurals.depose_avec, combien, combien),
                        stringResource(R.string.depose_le, quand, brouillon.dossier), Modifier.padding(bottom = 10.dp),
                    )
                } else if (rate != null) {
                    Encadre(
                        stringResource(R.string.depot_rate), stringResource(textes(rate).second), stringResource(R.string.depot_rien_ecrit), Modifier.padding(bottom = 10.dp),
                    ) { PetitBouton(stringResource(R.string.reessayer), { modele.deposer(tache, brouillon.id) }, actif = !enCours) }
                }
                Carte(espacement = 4.dp) {
                    Text(stringResource(R.string.brouillon_a_qui, brouillon.destinataire), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                    Text(stringResource(R.string.brouillon_quel_objet, brouillon.objet.ifBlank { stringResource(R.string.mail_sans_objet) }), style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire)
                    SelectionContainer {
                        Text(avecReperes(brouillon.texte), style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp, color = c.texte, modifier = Modifier.padding(top = 10.dp))
                    }
                }
                if (brouillon.manques > 0) {
                    Aide(
                        pluralStringResource(R.plurals.brouillon_manques, brouillon.manques, brouillon.manques, Brouillon.A_COMPLETER),
                        Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
                    )
                }
                if (modele.cleIa) {
                    FlowRow(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(R.string.plus_court to R.string.plus_court_demande, R.string.plus_ferme to R.string.plus_ferme_demande, R.string.plus_aimable to R.string.plus_aimable_demande).forEach { (nom, demande) ->
                            val libelle = stringResource(nom)
                            val consigne = stringResource(demande)
                            PetitBouton(libelle, { modele.retoucher(tache, brouillon.id, consigne, libelle.lowercase()) }, actif = !enCours)
                        }
                    }
                }
                if (boite && (!depose || combien > 0)) PiecesJointes(modele, tache, brouillon, depose, actif = !enCours) { joindre = true }

                if (depose) {
                    Aide(stringResource(R.string.depose_retouche), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                    return@Column
                }
                if (boite) {
                    BoutonPrincipal(
                        if (combien == 0) stringResource(R.string.deposer_dans) else pluralStringResource(R.plurals.deposer_avec, combien, combien),
                        { if (!enCours) modele.deposer(tache, brouillon.id) }, Modifier.padding(top = 20.dp),
                    )
                } else {
                    BoutonPrincipal(stringResource(R.string.copier_le_texte), copier, Modifier.padding(top = 20.dp))
                }
                Text(
                    stringResource(if (boite) R.string.brouillon_rien_envoye else R.string.brouillon_a_coller), style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp),
                )
                if (boite) TextButton(copier, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.copier_le_texte), color = c.accent)
                }
            }
        }
    }
    if (joindre) PanneauJoindre(modele, tache, brouillon, ajout) { joindre = false }
}

/** La longueur d'une demande de retouche, comme dans l'assistant. */
private const val DEMANDE_MAX = 500

private fun iconeDe(type: String) = if (type.startsWith("image/")) Traits.Image else Traits.Papier

/** Les fichiers joints au brouillon, avec de quoi en ajouter et en retirer tant qu'il n'est pas déposé. */
@Composable
private fun PiecesJointes(modele: TachesViewModel, tache: String, brouillon: Brouillon, depose: Boolean, actif: Boolean, onJoindre: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val combien = brouillon.pieces.size
    TitreSection(if (combien == 0) stringResource(R.string.pieces_jointes) else stringResource(R.string.pieces_jointes_combien, combien))
    if (brouillon.pieceOubliee) Invitation(stringResource(R.string.rien_nest_joint), stringResource(R.string.rien_nest_joint_texte), Modifier.padding(bottom = 10.dp))
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        brouillon.pieces.forEachIndexed { i, piece ->
            if (i > 0) Separateur()
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(iconeDe(piece.type), null, Modifier.size(24.dp), tint = c.texteSecondaire)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(piece.nom, style = MaterialTheme.typography.bodyLarge, color = c.texte)
                    Aide(Formatter.formatShortFileSize(contexte, piece.taille))
                }
                if (!depose) {
                    val dit = stringResource(R.string.retirer_dit, piece.nom)
                    TextButton({ modele.detacher(tache, brouillon.id, piece) }, Modifier.heightIn(min = 48.dp).semantics { contentDescription = dit }, enabled = actif) {
                        Text(stringResource(R.string.retirer), color = c.accent)
                    }
                }
            }
        }
        if (!depose) {
            if (combien > 0) Separateur()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(enabled = actif, role = Role.Button, onClick = onJoindre).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(KitIcones.Ajouter, null, Modifier.size(24.dp), tint = c.accent)
                Text(stringResource(R.string.joindre_un_fichier), style = MaterialTheme.typography.labelLarge, color = c.accent, modifier = Modifier.padding(start = 14.dp))
            }
        }
    }
}

/**
 * « Joindre à ce mail » : les fichiers de la tâche à cocher, et de quoi en prendre un sur le
 * téléphone. Rien n'est coché d'avance par l'assistant : c'est l'utilisateur qui choisit.
 */
@Composable
private fun PanneauJoindre(modele: TachesViewModel, tache: String, brouillon: Brouillon, ajout: Ajout, onFermer: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    val suivi = modele.suivi[tache]
    val mails = modele.mails.takeIf { modele.ouverte == tache }.orEmpty()
    // Chaque fichier possible, avec d'où il vient. Les pièces déjà jointes restent proposées, cochées.
    val possibles = suivi?.fichiers.orEmpty().sortedByDescending { it.modifie }.map { PieceJointe(Lecture.duDossier(it.nom), it.nom, it.type, it.taille) to null } +
        mails.sortedByDescending { it.date }.flatMap { mail -> mail.pieces.map { PieceJointe(Lecture.duMail(mail.cle, it.chemin), it.nom, it.type, it.taille.toLong()) to mail } }
    var choisis by rememberSaveable { mutableStateOf(brouillon.pieces.map { it.ref }) }
    Feuille(stringResource(R.string.joindre_titre), null, onFermer) { refermer ->
        Column(Modifier.padding(horizontal = 8.dp)) {
            TitreSection(stringResource(R.string.joindre_deja), Modifier.padding(top = 0.dp))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                if (possibles.isEmpty()) Aide(stringResource(R.string.joindre_aucun), Modifier.padding(16.dp))
                possibles.forEachIndexed { i, (piece, mail) ->
                    if (i > 0) Separateur()
                    val choisi = piece.ref in choisis
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp)
                            .toggleable(choisi, role = Role.Checkbox) { oui -> choisis = if (oui) choisis + piece.ref else choisis - piece.ref }.padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(choisi, null, colors = CheckboxDefaults.colors(checkedColor = c.accent, checkmarkColor = c.surAccent, uncheckedColor = c.texteSecondaire))
                        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                            Text(piece.nom, style = MaterialTheme.typography.bodyLarge, color = c.texte)
                            val taille = Formatter.formatShortFileSize(contexte, piece.taille)
                            Aide(if (mail == null) taille else stringResource(if (mail.envoye) R.string.joindre_envoye else R.string.joindre_recu, jourRecent(contexte, mail.date), taille))
                        }
                        Icon(iconeDe(piece.type), null, Modifier.size(24.dp), tint = c.texteSecondaire)
                    }
                }
            }
            TitreSection(stringResource(R.string.joindre_telephone))
            Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                @Composable fun ligne(icone: ImageVector, titre: Int, aide: Int, action: () -> Unit) = Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(role = Role.Button) {
                        // Les cases cochées comptent aussi quand on part chercher un fichier de plus.
                        refermer { modele.joindre(tache, brouillon.id, retenues(possibles.map { it.first }, brouillon, choisis)); action() }
                    }.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(icone, null, Modifier.size(24.dp), tint = c.texteSecondaire)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(stringResource(titre), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                        Aide(stringResource(aide))
                    }
                }
                ligne(Traits.Appareil, R.string.ajouter_photo, R.string.joindre_photo_aide, ajout.photographier)
                Separateur()
                ligne(Traits.Papier, R.string.ajouter_fichier, R.string.joindre_fichier_aide, ajout.choisir)
            }
            Aide(stringResource(R.string.joindre_note), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
        }
        BoutonPrincipal(
            if (choisis.isEmpty()) stringResource(R.string.joindre_rien) else pluralStringResource(R.plurals.joindre_fichiers, choisis.size, choisis.size),
            { refermer { modele.joindre(tache, brouillon.id, retenues(possibles.map { it.first }, brouillon, choisis)) } },
            Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp),
        )
    }
}

/** Les fichiers cochés, dans l'ordre ; ceux déjà joints le restent même si la tâche ne les montre plus. */
private fun retenues(possibles: List<PieceJointe>, brouillon: Brouillon, choisis: List<String>): List<PieceJointe> =
    (brouillon.pieces + possibles).distinctBy { it.ref }.filter { it.ref in choisis }

/** Le texte d'un brouillon, avec ses repères [À COMPLÉTER] en gras sur un fond doux : ils se voient sans la couleur seule. */
@Composable
private fun avecReperes(texte: String): AnnotatedString {
    val c = Kit.couleurs
    val morceaux = texte.split(Brouillon.A_COMPLETER)
    return buildAnnotatedString {
        morceaux.forEachIndexed { i, morceau ->
            append(morceau)
            if (i < morceaux.lastIndex) withStyle(SpanStyle(fontWeight = FontWeight.Bold, background = c.accentDoux, color = c.texteAccentDoux)) { append(Brouillon.A_COMPLETER) }
        }
    }
}

/**
 * Un devis lu par l'IA. Les montants sont relevés par elle : c'est écrit sous la lecture, et le PDF
 * reste à un geste.
 * Maquette : maquettes/07-etape-3-c-*.png, écran 10.
 */
@Composable
fun EcranDevis(devis: Devis, travail: Boolean, bandeau: SnackbarHostState, onOuvrir: (() -> Unit)?, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val inconnu = stringResource(R.string.devis_non_trouve)
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(devis.fournisseur.ifBlank { devis.fichier }, onRetour)
            if (travail) {
                val dit = stringResource(R.string.travail_en_cours)
                LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = c.accent, trackColor = c.separateur)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Aide(devis.fichier, Modifier.padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 10.dp))
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    listOf(
                        R.string.devis_date to devis.date, R.string.devis_validite to devis.validite, R.string.devis_ht to devis.totalHt,
                        R.string.devis_tva to devis.tva, R.string.devis_ttc to devis.totalTtc,
                    ).forEachIndexed { i, (nom, valeur) ->
                        if (i > 0) Separateur()
                        LigneValeur(stringResource(nom), valeur.ifBlank { inconnu })
                    }
                }
                Aide(stringResource(R.string.devis_a_verifier_sur_pdf), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                if (devis.conditions.isNotBlank()) {
                    TitreSection(stringResource(R.string.devis_conditions))
                    Carte { Text(devis.conditions, style = MaterialTheme.typography.bodyLarge, color = c.texte) }
                }
                if (devis.aVerifier.isNotEmpty()) {
                    TitreSection(stringResource(R.string.devis_points))
                    Carte(espacement = 8.dp) {
                        devis.aVerifier.forEach { Text(stringResource(R.string.puce_de_liste, it), style = MaterialTheme.typography.bodyLarge, color = c.texte) }
                    }
                }
                if (onOuvrir != null) BoutonSecondaire(stringResource(R.string.devis_ouvrir), onOuvrir, Modifier.padding(top = 24.dp))
            }
        }
    }
}
