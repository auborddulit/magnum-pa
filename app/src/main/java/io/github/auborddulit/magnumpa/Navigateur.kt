package io.github.auborddulit.magnumpa

import android.content.ActivityNotFoundException
import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri

/**
 * Ouvre [adresse] dans le navigateur du téléphone, par-dessus l'app : la page d'où vient un contact
 * trouvé sur le Web. L'app ne voit rien de ce qui s'y passe. Faux si l'adresse n'est pas en https, ou sans navigateur.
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
