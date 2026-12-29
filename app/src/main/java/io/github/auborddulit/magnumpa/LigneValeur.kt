package io.github.auborddulit.magnumpa

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import io.github.auborddulit.kit.LigneReglage

/**
 * Une ligne du kit avec sa valeur à droite, ou dessous si la place manque (longue adresse,
 * grande taille de texte) : le titre reste toujours lisible. Sans [onClick], la ligne ne se touche pas.
 */
@Composable
fun LigneValeur(titre: String, valeur: String, onClick: (() -> Unit)? = null, sousTitre: String? = null) {
    val dessous = (titre.length + valeur.length) * LocalDensity.current.fontScale > 34
    LigneReglage(titre, sousTitre = if (dessous) valeur else sousTitre, valeur = valeur.takeUnless { dessous }, onClick = onClick)
}
