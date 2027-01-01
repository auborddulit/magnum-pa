package io.github.auborddulit.magnumpa

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Les icônes que le kit n'a pas, au même trait que les siennes (24 × 24, 1,8, bouts ronds). */
object Traits {
    val Personne by lazy { icone("Personne", "M12 4a3.7 3.7 0 1 0 0 7.4a3.7 3.7 0 1 0 0-7.4z", "M5 20c.6-4 3.4-6 7-6s6.4 2 7 6") }
    val Horloge by lazy { icone("Horloge", "M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17z", "M12 7.5V12l3 2") }
    val Alerte by lazy { icone("Alerte", "M12 4L2.8 19.5h18.4z", "M12 10v4.5M12 17v.1") }
    val Papier by lazy { icone("Papier", "M6.5 3.5h7l4 4v13h-11z", "M13.5 3.5v4h4") }
    val Image by lazy { icone("Image", "M4 5h16v14H4z", "M4 16l4.5-4.5L13 16l3-3 4 4", "M15.5 8.2a1.2 1.2 0 1 0 0 2.4a1.2 1.2 0 1 0 0-2.4z") }
    val Appareil by lazy { icone("Appareil", "M4 7.5h3.5L9 5h6l1.5 2.5H20v11H4z", "M12 9.5a3.4 3.4 0 1 0 0 6.8a3.4 3.4 0 1 0 0-6.8z") }
    val Envoyer by lazy { icone("Envoyer", "M12 19V5M6 11l6-6 6 6") }

    private fun icone(nom: String, vararg chemins: String): ImageVector = ImageVector.Builder(nom, 24.dp, 24.dp, 24f, 24f).apply {
        chemins.forEach { d ->
            addPath(
                pathData = addPathNodes(d), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}
