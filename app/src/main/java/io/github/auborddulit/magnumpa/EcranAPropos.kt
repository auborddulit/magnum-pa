package io.github.auborddulit.magnumpa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Carte
import io.github.auborddulit.kit.EnTeteSecondaire
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.LigneReglage
import io.github.auborddulit.kit.Outfit
import io.github.auborddulit.kit.Separateur
import io.github.auborddulit.kit.TitreSection
import io.github.auborddulit.kit.base.R as KitR

private const val DEPOT = "https://github.com/auborddulit/magnum-pa"

/** Les bibliothèques embarquées et leur licence. À tenir à jour avec app/build.gradle.kts. */
private val BIBLIOTHEQUES = listOf(
    "OkHttp, Okio" to "Apache 2.0",
    "Angus Mail (IMAP), Jakarta Mail, Jakarta Activation" to "EPL 2.0",
    "AndroidX, Jetpack Compose, Room" to "Apache 2.0",
    "Kotlin, kotlinx.coroutines" to "Apache 2.0",
    "Kit graphisme" to "MIT",
    "Outfit" to "SIL OFL 1.1",
)

/** À propos, dans l'ordre du guide du kit (§ 8). Maquette : maquettes/04-etape-1-b-*.png, écran 8. */
@Composable
fun EcranAPropos(serveur: String?, boite: String?, onRetour: () -> Unit, cle: Boolean = false, web: Boolean = false) {
    val c = Kit.couleurs
    val liens = LocalUriHandler.current
    var bibliotheques by rememberSaveable { mutableStateOf(false) }
    // Sans navigateur sur le téléphone, le lien ne fait rien plutôt que de planter.
    fun ouvrir(adresse: String) {
        try { liens.openUri(adresse) } catch (_: IllegalArgumentException) { }
    }

    Scaffold { marges ->
        Column(Modifier.fillMaxSize().padding(marges)) {
            EnTeteSecondaire(stringResource(KitR.string.kit_a_propos), onRetour)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(painterResource(R.drawable.ic_trait), contentDescription = null, tint = c.texte, modifier = Modifier.size(68.dp))
                    Text(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Light, color = c.texteSecondaire)) { append(stringResource(R.string.nom_debut)) }
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.accent)) { append(stringResource(R.string.nom_fin)) }
                        },
                        fontFamily = Outfit, fontSize = 28.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        stringResource(R.string.a_propos_signature), style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic,
                        color = c.texteSecondaire, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Carte(interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneValeur(
                        stringResource(KitR.string.kit_version),
                        stringResource(R.string.a_propos_version, BuildConfig.VERSION_NAME),
                        onClick = { ouvrir("$DEPOT/blob/main/CHANGELOG.md") },
                    )
                }
                TitreSection(stringResource(KitR.string.kit_envoi_internet))
                Carte(espacement = 4.dp) {
                    Text(stringResource(R.string.a_propos_nextcloud), style = MaterialTheme.typography.bodyLarge, color = c.texte)
                    Text(
                        if (serveur != null) stringResource(R.string.a_propos_nextcloud_avec, serveur) else stringResource(R.string.a_propos_nextcloud_sans),
                        style = MaterialTheme.typography.bodySmall, lineHeight = 18.sp, color = c.texteSecondaire,
                    )
                    Text(stringResource(R.string.a_propos_boite), style = MaterialTheme.typography.bodyLarge, color = c.texte, modifier = Modifier.padding(top = 10.dp))
                    Text(
                        if (boite != null) stringResource(R.string.a_propos_boite_avec, boite) else stringResource(R.string.a_propos_boite_sans),
                        style = MaterialTheme.typography.bodySmall, lineHeight = 18.sp, color = c.texteSecondaire,
                    )
                    Text(stringResource(R.string.a_propos_claude), style = MaterialTheme.typography.bodyLarge, color = c.texte, modifier = Modifier.padding(top = 10.dp))
                    Text(
                        stringResource(if (cle) R.string.a_propos_claude_avec else R.string.a_propos_claude_sans),
                        style = MaterialTheme.typography.bodySmall, lineHeight = 18.sp, color = c.texteSecondaire,
                    )
                    if (cle) {
                        Text(stringResource(R.string.a_propos_web), style = MaterialTheme.typography.bodyLarge, color = c.texte, modifier = Modifier.padding(top = 10.dp))
                        Text(
                            stringResource(if (web) R.string.a_propos_web_avec else R.string.a_propos_web_sans),
                            style = MaterialTheme.typography.bodyMedium, color = c.texteSecondaire,
                        )
                    }
                    Aide(stringResource(R.string.a_propos_rien_ailleurs), Modifier.padding(top = 4.dp))
                }
                Carte(Modifier.padding(top = 16.dp), interieur = PaddingValues(0.dp), espacement = 0.dp) {
                    LigneReglage(stringResource(KitR.string.kit_licence), valeur = "GPL-3.0", onClick = { ouvrir("$DEPOT/blob/main/LICENSE") })
                    Separateur()
                    LigneReglage(stringResource(KitR.string.kit_code_source), valeur = "GitHub", onClick = { ouvrir(DEPOT) })
                    Separateur()
                    LigneReglage(stringResource(KitR.string.kit_auteur), valeur = "auborddulit")
                    Separateur()
                    LigneReglage(
                        stringResource(KitR.string.kit_bibliotheques), onClick = { bibliotheques = !bibliotheques }, chevron = !bibliotheques,
                    )
                    if (bibliotheques) BIBLIOTHEQUES.forEach { (nom, licence) -> LigneReglage(nom, sousTitre = licence) }
                }
                Text(
                    stringResource(R.string.a_propos_non_officielle), style = MaterialTheme.typography.labelSmall,
                    color = c.texteSecondaire, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                )
            }
        }
    }
}
