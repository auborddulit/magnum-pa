package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.EnTeteSecondaire

/** Le cadre commun : l'en-tête, puis le contenu qui défile. Un encadré qui arrive est amené à l'écran. */
@Composable
internal fun Cadre(titre: String, bandeau: SnackbarHostState, onRetour: () -> Unit, souci: Any?, contenu: @Composable ColumnScope.() -> Unit) {
    val defilement = rememberScrollState()
    // L'encadré arrive sous les champs : on descend jusqu'à lui, sinon le clavier le cacherait.
    LaunchedEffect(souci) { if (souci != null) defilement.animateScrollTo(defilement.maxValue) }
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(titre, onRetour)
            Column(Modifier.weight(1f).verticalScroll(defilement).padding(horizontal = 16.dp)) {
                contenu()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
