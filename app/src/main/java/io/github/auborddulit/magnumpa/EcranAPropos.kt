package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.auborddulit.kit.Bibliotheque
import io.github.auborddulit.kit.EcranAPropos
import io.github.auborddulit.kit.Encadre
import io.github.auborddulit.kit.EnvoiInternet
import io.github.auborddulit.kit.FicheAPropos

private const val DEPOT = "https://github.com/auborddulit/magnum-pa"

/** Les bibliothèques de l'app ; celles du kit s'ajoutent toutes seules. À tenir à jour avec app/build.gradle.kts. */
private val BIBLIOTHEQUES = listOf(
    Bibliotheque("OkHttp, Okio", "Apache 2.0", "https://github.com/square/okhttp"),
    Bibliotheque("Angus Mail (IMAP), Jakarta Mail, Jakarta Activation", "EPL 2.0", "https://github.com/eclipse-ee4j/angus-mail"),
)

/** À propos : l'écran du kit (guide, § 8). Ce fichier ne donne que les textes de l'app. */
@Composable
fun EcranAProposMagnum(serveur: String?, boite: String?, onRetour: () -> Unit, onQuoiDeNeuf: () -> Unit, cle: Boolean = false, web: Boolean = false) = Fond {
    EcranAPropos(
        icone = painterResource(R.drawable.ic_trait),
        debutNom = stringResource(R.string.nom_debut), finNom = stringResource(R.string.nom_fin),
        signature = stringResource(R.string.a_propos_signature),
        fiche = FicheAPropos(
            version = BuildConfig.VERSION_NAME, licence = "GPL-3.0", codeSource = DEPOT,
            envois = listOfNotNull(
                EnvoiInternet(
                    stringResource(R.string.a_propos_nextcloud),
                    if (serveur != null) stringResource(R.string.a_propos_nextcloud_avec, serveur) else stringResource(R.string.a_propos_nextcloud_sans),
                ),
                EnvoiInternet(
                    stringResource(R.string.a_propos_boite),
                    if (boite != null) stringResource(R.string.a_propos_boite_avec, boite) else stringResource(R.string.a_propos_boite_sans),
                ),
                EnvoiInternet(stringResource(R.string.a_propos_claude), stringResource(if (cle) R.string.a_propos_claude_avec else R.string.a_propos_claude_sans)),
                // La recherche sur le Web passe par Claude : sans clé, elle n'existe pas.
                if (cle) EnvoiInternet(stringResource(R.string.a_propos_web), stringResource(if (web) R.string.a_propos_web_avec else R.string.a_propos_web_sans)) else null,
            ),
            bibliotheques = BIBLIOTHEQUES,
            encadre = Encadre(stringResource(R.string.a_propos_non_officielle_titre), stringResource(R.string.a_propos_non_officielle)),
            signaler = "$DEPOT/issues",
        ),
        onRetour = onRetour, onQuoiDeNeuf = onQuoiDeNeuf,
    )
}

/** Le fond et les marges d'un écran entier du kit, qui a son propre en-tête. */
@Composable
internal fun Fond(contenu: @Composable () -> Unit) {
    Scaffold { marges -> Box(Modifier.fillMaxSize().padding(marges)) { contenu() } }
}
