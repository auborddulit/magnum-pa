package io.github.auborddulit.magnumpa

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

/**
 * Ouvre [adresse] dans le navigateur du téléphone, par-dessus l'app : c'est lui qui affiche la page
 * de connexion du Nextcloud, avec ses mots de passe enregistrés et sa double authentification.
 * L'app ne voit rien de ce qui s'y écrit. Faux si l'adresse n'est pas en https, ou sans navigateur.
 */
fun ouvrirDansLeNavigateur(contexte: Context, adresse: String): Boolean {
    if (!adresse.startsWith("https://")) return false
    return try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(contexte, adresse.toUri())
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}

/** Une fenêtre de navigateur, au trait comme les icônes du kit (24 × 24, trait de 1,8). Elle prend la couleur qu'on lui donne. */
val IconeNavigateur: ImageVector by lazy {
    ImageVector.Builder("Navigateur", 24.dp, 24.dp, 24f, 24f).apply {
        listOf("M5.5 5h13A2.5 2.5 0 0 1 21 7.5v9A2.5 2.5 0 0 1 18.5 19h-13A2.5 2.5 0 0 1 3 16.5v-9A2.5 2.5 0 0 1 5.5 5z", "M3 9.5h18", "M6 7.3h.01M8.3 7.3h.01").forEach { trait ->
            addPath(
                pathData = addPathNodes(trait), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}
