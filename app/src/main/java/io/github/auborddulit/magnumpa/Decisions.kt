package io.github.auborddulit.magnumpa

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.BoutonPrincipal
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.magnumpa.ia.Brouillon
import io.github.auborddulit.magnumpa.ia.PanneIa
import io.github.auborddulit.magnumpa.ia.Question
import io.github.auborddulit.magnumpa.taches.Suivi

/**
 * Une décision qui attend l'utilisateur : le nom de la tâche en petit, ce qu'il faut décider, une
 * ligne de contexte, puis les gestes. Le haut de la carte ouvre la tâche ; le lecteur d'écran lit
 * « tâche, question », puis chaque réponse, qui est un bouton.
 * Maquette : maquettes/07-etape-3-b-*.png, écran 6.
 */
@Composable
fun CarteDecision(tache: String?, titre: String, contexte: String?, onOuvrir: (() -> Unit)?, gestes: @Composable FlowRowScope.() -> Unit) {
    val c = Kit.couleurs
    Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
        val haut = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .then(if (onOuvrir != null) Modifier.clickable(role = Role.Button, onClick = onOuvrir) else Modifier.semantics(mergeDescendants = true) {})
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
        Column(haut, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (tache != null) Text(tache, style = MaterialTheme.typography.labelMedium, color = c.texteSecondaire, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(titre, style = MaterialTheme.typography.titleMedium, color = c.texte)
            if (!contexte.isNullOrBlank()) Text(contexte, style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = gestes,
        )
    }
}

/** Une question de l'assistant : ses réponses à toucher, et toujours de quoi écrire la sienne. Aucune n'est présélectionnée. */
@Composable
fun CarteQuestion(tache: String?, question: Question, onOuvrir: (() -> Unit)?, onReponse: (String) -> Unit) {
    var autre by rememberSaveable(question.id) { mutableStateOf(false) }
    CarteDecision(tache, question.question, question.contexte, onOuvrir) {
        question.choix.forEach { choix -> PetitBouton(choix, { onReponse(choix) }) }
        val texte = stringResource(if (question.choix.isEmpty()) R.string.repondre_points else R.string.autre)
        val dit = stringResource(R.string.autre_dit, question.question)
        PetitBouton(texte, { autre = true }, Modifier.semantics { contentDescription = dit })
    }
    if (autre) {
        PanneauSaisie(
            question.question, tache, stringResource(R.string.ta_reponse), stringResource(R.string.repondre),
            onValider = onReponse, onFermer = { autre = false },
        )
    }
}

/**
 * Un brouillon prêt : « Lire » l'ouvre en entier, « Déposer » le met dans les brouillons de la boîte.
 * Sans boîte mail ([onDeposer] null), « Copier » met son texte dans le presse-papiers.
 * Maquette : maquettes/08-etape-4-a-*.png, écran 1.
 */
@Composable
fun CarteBrouillon(tache: String?, brouillon: Brouillon, onOuvrir: (() -> Unit)?, onLire: () -> Unit, onCopier: () -> Unit, onDeposer: (() -> Unit)? = null, occupe: Boolean = false) {
    val debut = brouillon.texte.lineSequence().filter { it.isNotBlank() }.take(2).joinToString(" ")
    CarteDecision(tache, titreDe(brouillon), if (brouillon.pieceOubliee && onDeposer != null) stringResource(R.string.ci_joint_sans_piece) else debut, onOuvrir) {
        val titre = titreDe(brouillon)
        val lire = stringResource(R.string.lire_dit, titre)
        val copier = stringResource(R.string.copier_dit, titre)
        PetitBouton(stringResource(R.string.lire), onLire, Modifier.semantics { contentDescription = lire })
        val deposer = stringResource(R.string.deposer_dit, titre)
        // Le mail annonce une pièce jointe et rien n'est joint : on passe par sa lecture, où les fichiers se joignent.
        if (onDeposer != null && brouillon.pieceOubliee) return@CarteDecision
        if (onDeposer != null) PetitBoutonPlein(stringResource(R.string.deposer), { if (!occupe) onDeposer() }, Modifier.semantics { contentDescription = deposer })
        else PetitBoutonPlein(stringResource(R.string.copier), onCopier, Modifier.semantics { contentDescription = copier })
    }
}

/** « Réponse prête » pour un brouillon qui répond à un mail, « Relance prête » pour un mail que l'utilisateur écrira le premier. */
@Composable
fun titreDe(brouillon: Brouillon): String = stringResource(if (brouillon.mail.isEmpty()) R.string.relance_prete else R.string.reponse_prete)

/**
 * Des mails ramenés par des mots seuls : avant qu'ils partent vers l'IA, l'utilisateur les voit et
 * dit oui. « Voir les mails » ouvre la tâche, où il peut en écarter.
 */
@Composable
fun CarteAConfirmer(tache: String?, suivi: Suivi, onOuvrir: (() -> Unit)?, onVoir: () -> Unit, onOui: () -> Unit) {
    val mots = suivi.liens.mots.map { stringResource(R.string.entre_guillemets, it) }.joinToString(", ")
    CarteDecision(
        tache, pluralStringResource(R.plurals.mails_parlent_de, suivi.mails.size, suivi.mails.size, mots),
        stringResource(if (suivi.mails.size == 1) R.string.je_les_lis_un else R.string.je_les_lis), onOuvrir,
    ) {
        PetitBouton(stringResource(if (suivi.mails.size == 1) R.string.oui_lis_les_un else R.string.oui_lis_les), onOui)
        PetitBouton(stringResource(if (suivi.mails.size == 1) R.string.voir_les_mails_un else R.string.voir_les_mails), onVoir)
    }
}

/** Le geste principal d'une carte : plein, dans la couleur d'accent, au moins 48 dp de haut. */
@Composable
fun PetitBoutonPlein(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, actif: Boolean = true) {
    val c = Kit.couleurs
    Button(
        onClick = onClick, enabled = actif, modifier = modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.surAccent),
        contentPadding = PaddingValues(horizontal = 18.dp),
    ) { Text(texte, style = MaterialTheme.typography.labelLarge) }
}

/** Le panneau du bas où l'on écrit quelques mots : sa propre réponse, ou ce qu'il faut changer dans un brouillon. */
@Composable
fun PanneauSaisie(titre: String, sousTitre: String?, champ: String, bouton: String, onValider: (String) -> Unit, onFermer: () -> Unit) {
    var texte by rememberSaveable { mutableStateOf("") }
    Feuille(titre, sousTitre, onFermer) { refermer ->
        fun valider() { if (texte.isNotBlank()) refermer { onValider(texte.trim()) } }
        Column(Modifier.padding(horizontal = 8.dp)) {
            Champ(
                champ, texte, { texte = it.take(SAISIE_MAX) },
                clavier = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                actions = KeyboardActions(onDone = { valider() }),
            )
            BoutonPrincipal(bouton, ::valider, Modifier.padding(top = 16.dp), actif = texte.isNotBlank())
        }
    }
}

private const val SAISIE_MAX = 300

/** Le titre d'une panne de l'assistant, et quoi faire. */
@StringRes
fun textes(panne: PanneIa): Pair<Int, Int> = when (panne) {
    PanneIa.CLE_REFUSEE -> R.string.ia_cle_refusee to R.string.ia_cle_refusee_texte
    PanneIa.CREDIT_EPUISE -> R.string.ia_credit to R.string.ia_credit_texte
    PanneIa.PLAFOND_CLAUDE -> R.string.ia_plafond to R.string.ia_plafond_texte
    PanneIa.MODELE_INDISPONIBLE -> R.string.ia_modele to R.string.ia_modele_texte
    PanneIa.DEBORDEE -> R.string.ia_debordee to R.string.ia_debordee_texte
    PanneIa.SANS_RESEAU -> R.string.ia_reseau to R.string.ia_reseau_texte
    PanneIa.DEMANDE_REFUSEE -> R.string.ia_refus to R.string.ia_refus_texte
    PanneIa.TROP_GROS -> R.string.ia_trop_gros to R.string.ia_trop_gros_texte
    PanneIa.LIMITE_DU_JOUR -> R.string.ia_limite to R.string.ia_limite_texte
    PanneIa.REPONSE_INVALIDE -> R.string.ia_invalide to R.string.ia_invalide_texte
    PanneIa.STOCKAGE -> R.string.pb_stockage to R.string.pb_stockage_texte
    PanneIa.LIMITE_DES_RECHERCHES -> R.string.ia_limite_web to R.string.ia_limite_web_texte
    PanneIa.RECHERCHE_COUPEE -> R.string.ia_web_coupee to R.string.ia_web_coupee_texte
}
