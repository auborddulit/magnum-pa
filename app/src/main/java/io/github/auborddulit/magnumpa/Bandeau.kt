package io.github.auborddulit.magnumpa

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Kit

/** Le bandeau du bas, aux couleurs inversées du thème. */
@Composable
fun Bandeau(etat: SnackbarHostState) {
    val c = Kit.couleurs
    SnackbarHost(etat) {
        Snackbar(
            it, shape = RoundedCornerShape(14.dp), containerColor = c.texte, contentColor = c.fond,
            // La couleur d'accent manquerait de contraste sur ce fond inversé, dans certains thèmes.
            actionColor = c.fond,
        )
    }
}
