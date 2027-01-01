package io.github.auborddulit.magnumpa

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.auborddulit.kit.Aide
import io.github.auborddulit.kit.Kit
import io.github.auborddulit.kit.KitIcones

/**
 * La barre du bas où l'on parle à l'assistant : « Corrige-moi ou précise… » sur une tâche, « Dis-moi
 * quoi changer… » sur un brouillon. Elle reste là même quand il travaille. Dès qu'on y touche, [aide]
 * dit ce qui va se passer et les [amorces] commencent la phrase ; rien ne part sans le bouton d'envoi.
 * Maquettes : maquettes/09-clarte-c-*.png, écrans 9, 10 et 12.
 */
@Composable
fun BarreDeSaisie(
    invite: String, aide: String, amorces: List<String>, max: Int, envoyer: String, onEnvoyer: (String) -> Unit,
    /** Le « + » à gauche, et ce qu'il fait ; null pour ne pas le montrer. */
    ajouter: Pair<String, () -> Unit>? = null, actif: Boolean = true,
) {
    val c = Kit.couleurs
    var texte by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val interaction = remember { MutableInteractionSource() }
    val actuel by interaction.collectIsFocusedAsState()
    val champ = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val ouvert = actuel || texte.text.isNotEmpty()
    Column(Modifier.fillMaxWidth().background(c.fond).navigationBarsPadding().imePadding()) {
        // D'un bord à l'autre : la barre est posée devant la page.
        Spacer(Modifier.fillMaxWidth().height(1.dp).background(c.separateur))
        if (ouvert) {
            Aide(aide, Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp))
            if (amorces.isNotEmpty()) {
                FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    amorces.forEach { amorce ->
                        PetitBouton(amorce, {
                            // Ce qui est déjà écrit reste ; seul un début de phrase choisi avant est remplacé.
                            val suite = amorces.fold(texte.text) { t, a -> t.removePrefix("$a. ") }
                            val debut = "$amorce. $suite".take(max)
                            texte = TextFieldValue(debut, TextRange(debut.length))
                            champ.requestFocus()
                        })
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (ajouter != null) IconButton(ajouter.second, Modifier.size(48.dp)) { Icon(KitIcones.Ajouter, ajouter.first, tint = c.texteSecondaire) }
            BasicTextField(
                value = texte, onValueChange = { texte = if (it.text.length <= max) it else it.copy(text = it.text.take(max), selection = TextRange(minOf(it.selection.end, max))) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.texte), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences), maxLines = 5, interactionSource = interaction,
                modifier = Modifier.weight(1f).focusRequester(champ).semantics { contentDescription = invite },
                decorationBox = { dedans ->
                    val forme = RoundedCornerShape(24.dp)
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).background(c.carte, forme)
                            .border(if (actuel) 2.dp else 1.dp, if (actuel) c.accent else c.texteAttenue, forme).padding(horizontal = 18.dp, vertical = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (texte.text.isEmpty()) Text(invite, style = MaterialTheme.typography.bodyLarge, color = c.texteSecondaire)
                        dedans()
                    }
                },
            )
            if (ouvert) {
                IconButton(
                    onClick = { val net = texte.text.trim(); texte = TextFieldValue(); focus.clearFocus(); onEnvoyer(net) },
                    enabled = actif && texte.text.isNotBlank(), modifier = Modifier.size(48.dp), shape = CircleShape,
                    colors = IconButtonDefaults.iconButtonColors(containerColor = c.accent, contentColor = c.surAccent, disabledContainerColor = c.separateur, disabledContentColor = c.texteSecondaire),
                ) { Icon(Traits.Envoyer, envoyer) }
            }
        }
    }
}
