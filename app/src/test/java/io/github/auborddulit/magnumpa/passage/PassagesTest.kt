package io.github.auborddulit.magnumpa.passage

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import androidx.work.BackoffPolicy
import androidx.work.ListenableWorker.Result
import androidx.work.NetworkType
import io.github.auborddulit.magnumpa.Essais
import io.github.auborddulit.magnumpa.Preferences
import io.github.auborddulit.magnumpa.Rythme
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Quand Android lance les passages, ce qu'il fait après un échec, et ce que dit la notification. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr")
class PassagesTest {
    private val preferences = Preferences(Essais.app)
    private val notifications = shadowOf(Essais.app.getSystemService(NotificationManager::class.java))
    private val paris = ZoneId.of("Europe/Paris")
    /** Un mercredi matin. */
    private val mercredi = ZonedDateTime.of(2026, 12, 30, 10, 0, 0, 0, paris)

    private fun autoriser() { shadowOf(Essais.app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS) }

    @Test fun `au départ, un passage par semaine, le lundi vers midi`() {
        assertEquals(Rythme.SEMAINE, preferences.rythme)
        assertEquals(DayOfWeek.MONDAY, preferences.jour)
        assertEquals(12, preferences.heure)
        assertEquals(ZonedDateTime.of(2027, 1, 4, 12, 0, 0, 0, paris), Passages.prochain(Rythme.SEMAINE, DayOfWeek.MONDAY, 12, mercredi))
    }

    @Test fun `le prochain passage est le bon jour, et jamais dans le passé`() {
        val lundiMatin = ZonedDateTime.of(2027, 1, 4, 9, 0, 0, 0, paris)
        assertEquals(lundiMatin.withHour(12), Passages.prochain(Rythme.SEMAINE, DayOfWeek.MONDAY, 12, lundiMatin))
        // À l'heure dite ou après : c'est pour la semaine suivante.
        assertEquals(lundiMatin.withHour(12).plusWeeks(1), Passages.prochain(Rythme.SEMAINE, DayOfWeek.MONDAY, 12, lundiMatin.withHour(12)))
        assertEquals(ZonedDateTime.of(2027, 1, 1, 18, 0, 0, 0, paris), Passages.prochain(Rythme.SEMAINE, DayOfWeek.FRIDAY, 18, mercredi))
        assertEquals(mercredi.withHour(14), Passages.prochain(Rythme.JOUR, DayOfWeek.MONDAY, 14, mercredi))
        assertEquals(mercredi.plusDays(1).withHour(7), Passages.prochain(Rythme.JOUR, DayOfWeek.MONDAY, 7, mercredi))
        assertNull(Passages.prochain(Rythme.MAIN, DayOfWeek.MONDAY, 12, mercredi))
    }

    @Test fun `Android est chargé d'un passage par semaine ou par jour, avec du réseau, et d'attendre de plus en plus après un échec`() {
        val semaine = Passages(Essais.app, preferences).demande(mercredi)!!.workSpec
        assertEquals(TimeUnit.DAYS.toMillis(7), semaine.intervalDuration)
        // Du mercredi 10 h au lundi midi : cinq jours et deux heures.
        assertEquals(TimeUnit.HOURS.toMillis(5 * 24 + 2), semaine.initialDelay)
        assertEquals(NetworkType.CONNECTED, semaine.constraints.requiredNetworkType)
        assertEquals(BackoffPolicy.EXPONENTIAL, semaine.backoffPolicy)
        assertEquals(TimeUnit.MINUTES.toMillis(15), semaine.backoffDelayDuration)
        // Pas de service permanent : le passage n'est jamais « accéléré » ni mis au premier plan.
        assertFalse(semaine.expedited)

        preferences.rythme = Rythme.JOUR
        preferences.heure = 18
        val jour = Passages(Essais.app, preferences).demande(mercredi)!!.workSpec
        assertEquals(TimeUnit.DAYS.toMillis(1), jour.intervalDuration)
        assertEquals(TimeUnit.HOURS.toMillis(8), jour.initialDelay)

        preferences.rythme = Rythme.MAIN
        assertNull(Passages(Essais.app, preferences).demande(mercredi))
    }

    @Test fun `la notification ne donne que des chiffres, et elle est la seule`() {
        autoriser()
        preferences.prevenir = true
        val rappel = Rappel(Essais.app, preferences)
        assertEquals(Result.success(), Passage.suite(Fin.Fait(questions = 2, brouillons = 1), 0, rappel))
        val notification = notifications.allNotifications.single()
        assertEquals("2 questions · 1 brouillon", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Touche pour répondre.", notification.extras.getString(Notification.EXTRA_TEXT))
        // Des chiffres seulement : elle peut s'afficher écran verrouillé.
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.visibility)
        assertEquals(Rappel.CANAL, notification.channelId)

        // Le passage suivant remplace la notification, il n'en ajoute pas.
        Passage.suite(Fin.Fait(questions = 1, brouillons = 0), 0, rappel)
        assertEquals("1 question", notifications.allNotifications.single().extras.getString(Notification.EXTRA_TITLE))
        Passage.suite(Fin.Fait(questions = 0, brouillons = 3), 0, rappel)
        assertEquals("3 brouillons", notifications.allNotifications.single().extras.getString(Notification.EXTRA_TITLE))
    }

    @Test fun `un passage sans rien pour l'utilisateur ne dit rien, et retire l'ancienne notification`() {
        autoriser()
        preferences.prevenir = true
        val rappel = Rappel(Essais.app, preferences)
        assertEquals(Result.success(), Passage.suite(Fin.Fait(0, 0), 0, rappel))
        assertEquals(0, notifications.allNotifications.size)
        Passage.suite(Fin.Fait(1, 0), 0, rappel)
        Passage.suite(Fin.Fait(0, 0), 0, rappel)
        assertEquals(0, notifications.allNotifications.size)
        assertEquals(Result.success(), Passage.suite(Fin.PasPret, 0, rappel))
        assertEquals(0, notifications.allNotifications.size)
    }

    @Test fun `après un échec passager, Android réessaie en silence, puis je le dis une fois`() {
        autoriser()
        preferences.prevenir = true
        val rappel = Rappel(Essais.app, preferences)
        for (essais in 0..2) {
            assertEquals(Result.retry(), Passage.suite(Fin.PlusTard, essais, rappel))
            assertEquals(0, notifications.allNotifications.size)
        }
        assertEquals(Result.success(), Passage.suite(Fin.PlusTard, 3, rappel))
        val notification = notifications.allNotifications.single()
        assertEquals("Je n'ai pas pu faire le point", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Ouvre l'app\u00A0: je te dis quoi faire.", notification.extras.getString(Notification.EXTRA_TEXT))
    }

    @Test fun `un blocage que seul l'utilisateur peut lever est dit tout de suite, sans réessayer`() {
        autoriser()
        preferences.prevenir = true
        assertEquals(Result.success(), Passage.suite(Fin.Bloque, 0, Rappel(Essais.app, preferences)))
        assertEquals("Je n'ai pas pu faire le point", notifications.allNotifications.single().extras.getString(Notification.EXTRA_TITLE))
    }

    @Test fun `sans l'accord de l'utilisateur ou d'Android, aucune notification`() {
        // Au départ, l'utilisateur n'a rien demandé.
        assertFalse(preferences.prevenir)
        autoriser()
        Passage.suite(Fin.Fait(2, 1), 0, Rappel(Essais.app, preferences))
        assertEquals(0, notifications.allNotifications.size)

        // Il l'a demandé, mais Android a retiré l'autorisation depuis.
        preferences.prevenir = true
        shadowOf(Essais.app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val rappel = Rappel(Essais.app, preferences)
        assertFalse(rappel.permis())
        Passage.suite(Fin.Fait(2, 1), 0, rappel)
        Passage.suite(Fin.Bloque, 0, rappel)
        assertEquals(0, notifications.allNotifications.size)
        autoriser()
        assertTrue(rappel.permis())
    }
}
