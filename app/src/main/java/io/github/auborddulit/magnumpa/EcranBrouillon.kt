package io.github.auborddulit.magnumpa

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.Devis

/** Met le texte d'un brouillon dans le presse-papiers du téléphone. Faux si le téléphone refuse. */
fun copier(contexte: Context, brouillon: Brouillon): Boolean = try {
    contexte.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(brouillon.objet, brouillon.texte)) != null
} catch (_: RuntimeException) {
    false
}

/**
 * Un brouillon, à lire en entier : à qui, l'objet, le texte avec ses repères [À COMPLÉTER], puis les
 * retouches à toucher, « Déposer dans Brouillons » et « Copier le texte ». L'app n'envoie rien.
 * [boite] : une boîte mail est réglée ; sans elle, il ne reste que « Copier le texte ».
 * Maquettes : maquettes/08-etape-4-a-*.png, écrans 2 et 3 ; maquettes/08-etape-4-d-*.png, écran 15.
 */
@Composable
fun EcranBrouillon(modele: TachesViewModel, tache: String, brouillon: Brouillon, boite: Boolean, bandeau: SnackbarHostState, onRetour: () -> Unit) {
    val c = Kit.couleurs
    val contexte = LocalContext.current
    var autre by rememberSaveable { mutableStateOf(false) }
    val enDepot = modele.enDepot != null
    val enCours = modele.enRetouche != null || enDepot
    val rate = modele.depotsRates[brouillon.id]
    val copier = { if (copier(contexte, brouillon)) modele.copie(tache, brouillon.id) else modele.dire(Raison.TELEPHONE) }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(titreDe(brouillon), onRetour)
            if (enCours) {
                val dit = stringResource(if (enDepot) R.string.depot_en_cours else R.string.retouche_en_cours)
                LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = dit }, color = c.accent, trackColor = c.separateur)
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Carte(Modifier.padding(top = 8.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneValeur(stringResource(R.string.brouillon_a), brouillon.destinataire)
                    Separateur()
                    LigneValeur(stringResource(R.string.brouillon_objet), brouillon.objet.ifBlank { stringResource(R.string.mail_sans_objet) })
                }
                if (brouillon.depose > 0) {
                    // Où il est, et ce qu'il reste à faire : l'envoyer soi-même.
                    Text(
                        stringResource(R.string.depose_le, quandLu(contexte, brouillon.depose).let { if (it.startsWith("à ") || it.startsWith("at ")) stringResource(R.string.depose_aujourdhui, it) else it }, brouillon.dossier),
                        style = MaterialTheme.typography.bodyMedium, color = c.texteAccentDoux,
                        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().background(c.accentDoux, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                } else if (rate != null) {
                    Encadre(
                        stringResource(R.string.depot_rate), stringResource(textes(rate).second), stringResource(R.string.depot_rien_ecrit), Modifier.padding(top = 10.dp),
                    ) { PetitBouton(stringResource(R.string.reessayer), { modele.deposer(tache, brouillon.id) }, actif = !enCours) }
                }
                Carte(Modifier.padding(top = 10.dp)) {
                    SelectionContainer {
                        Text(avecReperes(brouillon.texte), style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp, color = c.texte)
                    }
                }
                if (brouillon.manques > 0) {
                    Aide(
                        pluralStringResource(R.plurals.brouillon_manques, brouillon.manques, brouillon.manques, Brouillon.A_COMPLETER),
                        Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp),
                    )
                }

                if (modele.cleIa) {
                    TitreSection(stringResource(R.string.retoucher))
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(R.string.plus_court to R.string.plus_court_demande, R.string.plus_ferme to R.string.plus_ferme_demande, R.string.plus_aimable to R.string.plus_aimable_demande).forEach { (nom, demande) ->
                            val libelle = stringResource(nom)
                            val consigne = stringResource(demande)
                            Puce(libelle) { modele.retoucher(tache, brouillon.id, consigne, libelle.lowercase()) }
                        }
                        PetitBouton(stringResource(R.string.autre), { autre = true }, actif = !enCours)
                    }
                    Aide(stringResource(R.string.retouche_compte), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                }

                if (brouillon.depose > 0) {
                    Aide(stringResource(R.string.depose_retouche), Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
                    return@Column
                }
                if (boite) {
                    BoutonPrincipal(stringResource(R.string.deposer_dans), { if (!enCours) modele.deposer(tache, brouillon.id) }, Modifier.padding(top = 24.dp))
                    TextButton(copier, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.copier_le_texte), color = c.accent)
                    }
                } else {
                    BoutonPrincipal(stringResource(R.string.copier_le_texte), copier, Modifier.padding(top = 24.dp))
                }
                Text(
                    stringResource(if (boite) R.string.brouillon_rien_envoye else R.string.brouillon_a_coller), style = MaterialTheme.typography.bodySmall, color = c.texteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp),
                )
            }
        }
    }

    if (autre) {
        val libelle = stringResource(R.string.retouche_libre)
        PanneauSaisie(
            stringResource(R.string.que_changer), titreDe(brouillon), stringResource(R.string.que_changer_champ), stringResource(R.string.reecrire),
            onValider = { modele.retoucher(tache, brouillon.id, it, libelle) }, onFermer = { autre = false },
        )
    }
}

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
