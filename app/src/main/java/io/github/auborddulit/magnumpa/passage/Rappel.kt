package io.github.auborddulit.magnumpa.passage

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import io.github.auborddulit.magnumpa.MainActivity
import io.github.auborddulit.magnumpa.Preferences
import io.github.auborddulit.magnumpa.R

/**
 * La notification d'un passage : une seule, avec des chiffres seulement. Jamais un nom, un objet ni
 * un titre de tâche : elle peut s'afficher sur l'écran verrouillé. Rien n'est dit quand rien n'attend.
 * Maquette : maquettes/08-etape-4-b-*.png, écran 6.
 */
class Rappel(private val contexte: Context, private val preferences: Preferences = Preferences(contexte)) {
    private val notifications = contexte.getSystemService(NotificationManager::class.java)

    /** Vrai si Android laisse l'app prévenir : l'autorisation est donnée, et les notifications ne sont pas coupées. */
    fun permis(): Boolean =
        (Build.VERSION.SDK_INT < 33 || contexte.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            notifications.areNotificationsEnabled()

    /** Après un passage : dit combien de questions et de brouillons attendent. Sans rien qui attende, retire l'ancienne et ne dit rien. */
    fun attendent(questions: Int, brouillons: Int) {
        if (questions + brouillons <= 0) return notifications.cancel(NUMERO)
        val r = contexte.resources
        val titre = listOfNotNull(
            questions.takeIf { it > 0 }?.let { r.getQuantityString(R.plurals.notif_questions, it, it) },
            brouillons.takeIf { it > 0 }?.let { r.getQuantityString(R.plurals.notif_brouillons, it, it) },
        ).joinToString(" · ")
        montrer(titre, contexte.getString(R.string.notif_touche))
    }

    /** Le passage n'a pas pu se faire : l'app dira quoi faire. Aucun détail ici. */
    fun bloque() = montrer(contexte.getString(R.string.notif_bloque), contexte.getString(R.string.notif_bloque_texte))

    private fun montrer(titre: String, texte: String) {
        if (!preferences.prevenir || !permis()) return
        notifications.createNotificationChannel(
            NotificationChannel(CANAL, contexte.getString(R.string.notif_canal), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = contexte.getString(R.string.notif_canal_texte)
            },
        )
        val ouvrir = PendingIntent.getActivity(
            contexte, 0, Intent(contexte, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        notifications.notify(
            NUMERO,
            Notification.Builder(contexte, CANAL)
                .setSmallIcon(R.drawable.ic_trait).setContentTitle(titre).setContentText(texte)
                .setContentIntent(ouvrir).setAutoCancel(true).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                // Des chiffres seulement : elle peut se lire écran verrouillé.
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .build(),
        )
    }

    companion object {
        const val CANAL = "passages"
        /** Toujours le même numéro : une nouvelle notification remplace l'ancienne. */
        const val NUMERO = 1
    }
}
