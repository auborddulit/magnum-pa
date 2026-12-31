package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.kit.nextcloud.EcranConnexionNextcloud

/**
 * La connexion au Nextcloud : l'écran du kit (guide, § 10). Sert au premier compte, et à se
 * reconnecter quand le Nextcloud refuse l'accès enregistré. « Annuler » ramène d'où l'on vient.
 */
@Composable
fun EcranCompte(modele: CompteViewModel, bandeau: SnackbarHostState, onFermer: () -> Unit) {
    Scaffold(snackbarHost = { Bandeau(bandeau) }) { marges ->
        EcranConnexionNextcloud(
            modele.pilote,
            icone = painterResource(R.drawable.ic_trait),
            debutNom = stringResource(R.string.nom_debut), finNom = stringResource(R.string.nom_fin),
            phrase = stringResource(R.string.connexion_phrase),
            appServeur = stringResource(R.string.connexion_app_serveur),
            modifier = Modifier.padding(marges),
            signature = stringResource(R.string.a_propos_signature),
            adresseDeDepart = modele.serveur.orEmpty(),
            onFermer = onFermer,
        )
    }
}
