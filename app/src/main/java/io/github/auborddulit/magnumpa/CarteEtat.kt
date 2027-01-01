package io.github.auborddulit.magnumpa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones
import io.github.auborddulit.magnumpa.ia.Etape
import io.github.auborddulit.magnumpa.ia.Stade

/** L'allure de la carte d'état : [PLEIN] quand c'est à l'utilisateur d'agir, [DOUX] sinon, [ALERTE] quand quelque chose a raté. */
enum class Ton { PLEIN, DOUX, ALERTE }

/**
 * La carte du haut : où on en est, en un coup d'œil, et si l'utilisateur a quelque chose à faire. Le
 * titre dit tout ; la couleur et l'icône ne font que le répéter. Sans [icone], elle tourne : l'app travaille.
 * Maquettes : maquettes/09-clarte-a-*.png et 09-clarte-b-*.png.
 */
@Composable
fun CarteEtat(ton: Ton, icone: ImageVector?, titre: String, texte: String?, modifier: Modifier = Modifier, suite: @Composable ColumnScope.() -> Unit = {}) {
    val c = Kit.couleurs
    val (fond, encre) = when (ton) {
        Ton.PLEIN -> c.accent to c.surAccent
        Ton.DOUX -> c.accentDoux to c.texteAccentDoux
        Ton.ALERTE -> c.carte to c.texte
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(fond).padding(horizontal = 16.dp, vertical = 16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icone == null) Tourne(26.dp, encre, encre.copy(alpha = 0.25f)) else Icon(icone, null, Modifier.size(26.dp), tint = if (ton == Ton.ALERTE) c.erreur else encre)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(titre, style = MaterialTheme.typography.titleLarge, color = encre, modifier = Modifier.semantics { heading() })
            if (!texte.isNullOrBlank()) Text(texte, style = MaterialTheme.typography.bodyMedium, color = if (ton == Ton.ALERTE) c.texteSecondaire else encre)
            suite()
        }
    }
}

/** L'avancement d'un passage, sous la carte « Je travaille… ». */
@Composable
fun Avancement(fait: Int, sur: Int) {
    val c = Kit.couleurs
    LinearProgressIndicator(
        progress = { if (sur == 0) 0f else (fait - 0.5f) / sur }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        color = c.accent, trackColor = c.fond, drawStopIndicator = {},
    )
}

/** Un petit cercle qui tourne. Le texte à côté dit ce qui se fait : le lecteur d'écran n'a pas besoin de lui. */
@Composable
fun Tourne(taille: Dp, couleur: Color = Kit.couleurs.accent, piste: Color = Kit.couleurs.separateur) {
    CircularProgressIndicator(Modifier.size(taille), color = couleur, trackColor = piste, strokeWidth = 3.dp)
}

/** Une ligne du fil. [tourne] : c'est l'app qui s'en occupe, en ce moment. */
class Ligne(val titre: String, val detail: String, val stade: Stade, val tourne: Boolean = false)

fun Etape.enLigne() = Ligne(titre, detail, stade)

/**
 * Un fil d'étapes, de haut en bas : faites (coche), en cours (point plein, en gras), à venir (cercle
 * vide). Le lecteur d'écran dit le stade de chacune.
 */
@Composable
fun Fil(lignes: List<Ligne>) {
    val c = Kit.couleurs
    Carte(espacement = 0.dp) {
        lignes.forEachIndexed { i, ligne ->
            val stade = stringResource(
                when (ligne.stade) {
                    Stade.FAITE -> R.string.stade_faite
                    Stade.EN_COURS -> R.string.stade_en_cours
                    Stade.A_VENIR -> R.string.stade_a_venir
                },
            )
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics(mergeDescendants = true) { stateDescription = stade }, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.width(24.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    when {
                        ligne.tourne -> Box(Modifier.size(24.dp), Alignment.Center) { Tourne(20.dp) }
                        ligne.stade == Stade.FAITE -> Box(Modifier.size(24.dp).background(c.accentDoux, CircleShape), Alignment.Center) {
                            Icon(KitIcones.Fait, null, Modifier.size(16.dp), tint = c.texteAccentDoux)
                        }
                        ligne.stade == Stade.EN_COURS -> Box(Modifier.size(24.dp).background(c.accent, CircleShape), Alignment.Center) { Box(Modifier.size(10.dp).background(c.surAccent, CircleShape)) }
                        else -> Box(Modifier.size(24.dp).border(2.dp, c.texteAttenue, CircleShape))
                    }
                    if (i < lignes.lastIndex) Box(Modifier.padding(vertical = 2.dp).width(2.dp).weight(1f).background(c.separateur))
                }
                Column(Modifier.weight(1f).heightIn(min = 24.dp).padding(bottom = if (i < lignes.lastIndex) 14.dp else 0.dp)) {
                    val present = ligne.stade == Stade.EN_COURS
                    Text(ligne.titre, style = MaterialTheme.typography.bodyLarge, fontWeight = if (present) FontWeight.SemiBold else null, color = c.texte)
                    if (ligne.detail.isNotBlank()) Text(
                        ligne.detail, style = MaterialTheme.typography.bodySmall, fontWeight = if (present && !ligne.tourne) FontWeight.SemiBold else null,
                        color = if (present && !ligne.tourne) c.accent else c.texteSecondaire,
                    )
                }
            }
        }
    }
}
