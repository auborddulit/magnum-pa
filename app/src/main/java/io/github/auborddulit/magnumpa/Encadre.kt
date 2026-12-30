package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.padding
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.magnumpa.mail.PanneMail
import io.github.auborddulit.magnumpa.nextcloud.Panne

/** Ce qui s'est passé, quoi faire, puis ce qui reste intact. Lu tout de suite par le lecteur d'écran. */
@Composable
fun Encadre(titre: String, texte: String, intact: String?, modifier: Modifier = Modifier, boutons: @Composable ColumnScope.() -> Unit = {}) {
    val c = Kit.couleurs
    Carte(
        modifier.border(1.dp, c.erreur, RoundedCornerShape(16.dp)).semantics { liveRegion = LiveRegionMode.Polite },
        espacement = 4.dp,
    ) {
        Text(titre, style = MaterialTheme.typography.titleMedium, color = c.erreur)
        Text(texte, style = MaterialTheme.typography.bodyMedium, color = c.texte)
        if (intact != null) Aide(intact)
        boutons()
    }
}

/** Une invitation, sans alarme : un titre, une phrase et un geste. Pour ce qui reste à brancher. */
@Composable
fun Invitation(titre: String, texte: String, modifier: Modifier = Modifier, boutons: @Composable ColumnScope.() -> Unit = {}) {
    val c = Kit.couleurs
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.accentDoux).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(titre, style = MaterialTheme.typography.titleMedium, color = c.texteAccentDoux)
        Text(texte, style = MaterialTheme.typography.bodyMedium, color = c.texteAccentDoux)
        boutons()
    }
}

/** Un petit bouton à contour, pour agir depuis un encadré. Il fait au moins 48 dp de haut. */
@Composable
fun PetitBouton(texte: String, onClick: () -> Unit, modifier: Modifier = Modifier, actif: Boolean = true) {
    val c = Kit.couleurs
    OutlinedButton(
        onClick = onClick, enabled = actif, modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, c.texteAttenue),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = c.texte),
        contentPadding = PaddingValues(horizontal = 18.dp),
    ) { Text(texte, style = MaterialTheme.typography.labelLarge) }
}

/** Le titre d'un champ à corriger, et quoi écrire. */
@StringRes
fun textes(champ: Champs): Pair<Int, Int> = when (champ) {
    Champs.ADRESSE -> R.string.pb_champ to R.string.pb_adresse
    Champs.ADRESSE_NON_CHIFFREE -> R.string.pb_non_chiffree to R.string.pb_non_chiffree_texte
    Champs.IDENTIFIANT -> R.string.pb_champ to R.string.pb_identifiant
    Champs.MOT_DE_PASSE -> R.string.pb_champ to R.string.pb_mot_de_passe
    Champs.MOT_DE_PASSE_A_RETAPER -> R.string.pb_champ to R.string.pb_mot_de_passe_retaper
    Champs.ENREGISTREMENT -> R.string.pb_enregistrement to R.string.pb_enregistrement_texte
    Champs.SANS_NAVIGATEUR -> R.string.pb_sans_navigateur to R.string.pb_sans_navigateur_texte
}

/** Le titre d'une panne du Nextcloud, et quoi faire. */
fun textes(panne: Panne): Pair<Int, Int> = when (panne) {
    Panne.IDENTIFIANTS_REFUSES -> R.string.pb_refusee to R.string.pb_refusee_texte
    Panne.ACCES_REFUSE -> R.string.pb_acces to R.string.pb_acces_texte
    Panne.SERVEUR_INTROUVABLE -> R.string.pb_introuvable to R.string.pb_introuvable_texte
    Panne.SERVEUR_MUET -> R.string.pb_muet to R.string.pb_muet_texte
    Panne.SANS_RESEAU -> R.string.pb_reseau to R.string.pb_reseau_texte
    Panne.CERTIFICAT_REFUSE -> R.string.pb_certificat to R.string.pb_certificat_texte
    Panne.CHIFFREMENT_IMPOSSIBLE -> R.string.pb_chiffrement to R.string.pb_chiffrement_texte
    Panne.PAS_UN_NEXTCLOUD -> R.string.pb_pas_nextcloud to R.string.pb_pas_nextcloud_texte
    Panne.RENVOIE_AILLEURS -> R.string.pb_ailleurs to R.string.pb_ailleurs_texte
    Panne.SERVEUR_OCCUPE -> R.string.pb_occupe to R.string.pb_occupe_texte
    Panne.LISTE_INTROUVABLE -> R.string.pb_liste to R.string.pb_liste_texte
    Panne.STOCKAGE -> R.string.pb_stockage to R.string.pb_stockage_texte
    Panne.PLUS_DE_PLACE -> R.string.pb_place to R.string.pb_place_texte
    Panne.NAVIGATEUR_IMPOSSIBLE -> R.string.pb_navigateur to R.string.pb_navigateur_texte
    Panne.ACCORD_TROP_TARD -> R.string.pb_trop_tard to R.string.pb_trop_tard_texte
    Panne.REPONSE_ILLISIBLE, Panne.AUTRE -> R.string.pb_autre to R.string.pb_autre_texte
}

/** Le titre d'une panne de la boîte mail, et quoi faire. */
fun textes(panne: PanneMail): Pair<Int, Int> = when (panne) {
    PanneMail.IDENTIFIANTS_REFUSES -> R.string.pbm_refusee to R.string.pbm_refusee_texte
    PanneMail.SERVEUR_INTROUVABLE -> R.string.pbm_introuvable to R.string.pbm_introuvable_texte
    PanneMail.SERVEUR_MUET -> R.string.pbm_muet to R.string.pbm_muet_texte
    PanneMail.CERTIFICAT_REFUSE -> R.string.pb_certificat to R.string.pbm_certificat_texte
    PanneMail.CHIFFREMENT_IMPOSSIBLE -> R.string.pb_chiffrement to R.string.pb_chiffrement_texte
    PanneMail.STOCKAGE -> R.string.pb_stockage to R.string.pb_stockage_texte
    PanneMail.AUTRE -> R.string.pbm_autre to R.string.pbm_autre_texte
}

/** Sur l'accueil, les coupures de réseau se disent toutes de la même façon : « Nextcloud injoignable ». */
fun textesAccueil(panne: Panne): Pair<Int, Int> = when (panne) {
    Panne.SERVEUR_INTROUVABLE, Panne.SERVEUR_MUET, Panne.SANS_RESEAU -> R.string.pb_injoignable to R.string.pb_injoignable_texte
    else -> textes(panne)
}
