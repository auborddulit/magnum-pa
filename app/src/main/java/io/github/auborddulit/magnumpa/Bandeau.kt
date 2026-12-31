package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.BandeauHote

/** Le bandeau du kit, pour un écran sans bouton flottant. Avec un bouton, `CadreEcran` le pose lui-même. */
@Composable
fun Bandeau(etat: SnackbarHostState) = BandeauHote(etat, Modifier.padding(bottom = 16.dp))
