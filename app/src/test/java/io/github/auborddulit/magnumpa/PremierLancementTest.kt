package io.github.auborddulit.magnumpa

import androidx.test.platform.app.InstrumentationRegistry
import android.net.Uri
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import io.github.auborddulit.kit.Accent
import io.github.auborddulit.kit.ModeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.TimeUnit
import org.junit.rules.ExternalResource
import org.robolectric.annotation.Config

/** Les gestes de base sur le téléphone, avec la vraie app, rejoués à chaque fabrication. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "fr-w412dp-h915dp-xxhdpi")
class PremierLancementTest {
    /** Sur le téléphone, Android prépare le planificateur des passages avant l'app ; ici, c'est à l'essai de le faire. */
    @get:Rule(order = 0) val planificateur = object : ExternalResource() {
        override fun before() = WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }
    @get:Rule(order = 1) val regle = createAndroidComposeRule<MainActivity>()

    @Test
    fun `l'accueil vide s'affiche en francais`() {
        regle.onNodeWithContentDescription("Magnum P.A.").assertIsDisplayed()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
        regle.onNodeWithText("Ajouter mon Nextcloud").assertIsDisplayed()
        // Sans compte, pas de bouton « Faire le point ».
        regle.onNodeWithContentDescription("Faire le point").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "en-w412dp-h915dp-xxhdpi")
    fun `l'accueil vide s'affiche en anglais`() {
        regle.onNodeWithText("No Nextcloud yet").assertIsDisplayed()
        regle.onNodeWithText("Add my Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `le theme et la couleur choisis restent apres une fermeture`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Sombre").performScrollTo().performClick()
        regle.onNodeWithContentDescription("Grenat").performScrollTo().performClick()

        val preferences = Preferences(regle.activity)
        assertEquals(ModeTheme.SOMBRE, preferences.theme)
        assertEquals(Accent.GRENAT, preferences.accent)

        regle.activityRule.scenario.recreate()
        regle.onNodeWithText("Sombre").assertIsSelected()
        regle.onNodeWithContentDescription("Grenat").assertIsSelected()
    }

    @Test
    fun `la langue choisie est confiee a Android, qui la garde`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("English").performScrollTo().performClick()
        // Depuis Android 13, c'est le téléphone qui garde la langue de chaque app et redessine l'écran.
        val gardee = regle.activity.getSystemService(android.app.LocaleManager::class.java).applicationLocales.toLanguageTags()
        assertEquals("en", gardee)
        assertEquals("en", Langue.actuelle(regle.activity))
    }

    @Test
    @Config(sdk = [32])
    fun `avant Android 13, la langue choisie s'applique tout de suite et reste apres une fermeture`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Langue").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("English").performScrollTo().performClick()
        regle.waitForIdle()
        regle.onNodeWithText("Language").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("English").assertIsSelected()
        regle.activityRule.scenario.recreate()
        regle.onNodeWithText("Language").performScrollTo().assertIsDisplayed()
        regle.onNodeWithText("Français").performClick()
        regle.waitForIdle()
        regle.onNodeWithText("Langue").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `la fleche et le retour du telephone ramenent a l'accueil`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()

        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("Apparence").assertIsDisplayed()
        regle.runOnUiThread { regle.activity.onBackPressedDispatcher.onBackPressed() }
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `sans compte, les reglages ne proposent pas encore de liste`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        // Trois choses restent à ajouter : le Nextcloud, la boîte mail et la clé Claude.
        assertEquals(3, regle.onAllNodesWithText("À ajouter").fetchSemanticsNodes().size)
        regle.onNodeWithText("Liste de tâches").assertDoesNotExist()
        regle.onNodeWithText("Dossier des PDF").assertDoesNotExist()
        regle.onNodeWithText("Dossier des envoyés").assertDoesNotExist()
        regle.onNodeWithText("Période de recherche").assertExists()
    }

    @Test
    fun `l'ecran Compte dit ce qui manque, et refuse une adresse non chiffree`() {
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        regle.onNodeWithText("Ton mot de passe n'entre jamais dans l'app.", substring = true).assertIsDisplayed()
        regle.onNodeWithText("Se connecter").performClick()
        regle.onNodeWithText("Écris l'adresse de ton Nextcloud, par exemple cloud.exemple.fr.").assertExists()
        regle.onNodeWithContentDescription("Adresse de ton Nextcloud").performTextInput("http://cloud.exemple.fr")
        regle.onNodeWithText("Se connecter").performClick()
        regle.onNodeWithText("Adresse non chiffrée").assertExists()
        regle.onNodeWithText("Rien n'a été enregistré.").assertExists()
        // Avec une adresse non chiffrée, la connexion manuelle ne s'ouvre pas non plus.
        regle.onNodeWithText("Se connecter avec un mot de passe d'application").performScrollTo().performClick()
        regle.onNodeWithText("Connexion manuelle").assertDoesNotExist()
        regle.onNodeWithText("Adresse non chiffrée").assertExists()
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `la connexion manuelle demande un mot de passe d'application, pas celui du compte`() {
        regle.onNodeWithText("Ajouter mon Nextcloud").performClick()
        regle.onNodeWithContentDescription("Adresse de ton Nextcloud").performTextInput("cloud.exemple.fr/index.php/login")
        regle.onNodeWithText("Se connecter avec un mot de passe d'application").performScrollTo().performClick()
        regle.onNodeWithText("Connexion manuelle").assertIsDisplayed()
        regle.onNodeWithText("Pour cloud.exemple.fr").assertIsDisplayed()
        regle.onNodeWithText("Ne mets pas le mot de passe de ton compte.", substring = true).assertExists()
        regle.onNodeWithText("Enregistrer et tester").performScrollTo().performClick()
        regle.onNodeWithText("Écris ton identifiant Nextcloud.", substring = true).assertExists()
        regle.runOnUiThread { regle.activity.onBackPressedDispatcher.onBackPressed() }
        regle.onNodeWithText("Compte Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `A propos dit ce qui sort du telephone`() {
        regle.onNodeWithContentDescription("Réglages").performClick()
        regle.onNodeWithText("À propos").performScrollTo().performClick()
        regle.onNodeWithText("Il mène l'enquête sur ta paperasse.").assertIsDisplayed()
        regle.onNodeWithText("pour lire ta liste de tâches, et pour ranger dans le dossier Assistant-IA/ les PDF et photos que tu ajoutes, par une liaison chiffrée. Rien d'autre n'y est modifié.", substring = true).assertExists()
        regle.onNodeWithText("pour retrouver les mails liés à tes tâches, par une liaison chiffrée. Je n'y modifie rien, et je n'y marque rien comme lu.", substring = true).assertExists()
        regle.onNodeWithText("Rien n'est envoyé ailleurs.").assertExists()
        regle.onNodeWithText("GPL-3.0").assertExists()
        regle.onNodeWithText("Bibliothèques").performScrollTo().performClick()
        regle.onNodeWithText("OkHttp, Okio").assertExists()
        regle.onNodeWithText("Angus Mail (IMAP), Jakarta Mail, Jakarta Activation").assertExists()
    }

    private fun partager(adresse: String) {
        val demande = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, Uri.parse(adresse))
        regle.activityRule.scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, demande) }
    }

    @Test
    fun `un fichier partage par une autre app ouvre Pour quelle tache`() {
        partager("content://autre.app/documents/Scan.pdf")
        regle.onNodeWithText("Pour quelle tâche\u00A0?").assertIsDisplayed()
        // La flèche referme l'écran sans rien ranger.
        regle.onNodeWithContentDescription("Retour").performClick()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `un chemin de fichier n'est jamais accepte en partage`() {
        // Une app malveillante pourrait désigner ainsi les fichiers de l'app elle-même.
        partager("file://" + regle.activity.getDatabasePath("magnum").path)
        regle.onNodeWithText("Pour quelle tâche\u00A0?").assertDoesNotExist()
        regle.onNodeWithText("Aucun Nextcloud").assertIsDisplayed()
    }

    @Test
    fun `l'app ne demande que le reseau, la notification et de quoi reprendre ses passages`() {
        val paquet = regle.activity.packageName
        val permissions = regle.activity.packageManager
            .getPackageInfo(paquet, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
            .filterNot { it.startsWith(paquet) }
        assertEquals(
            setOf(
                Manifest.permission.INTERNET,
                // La notification d'un passage : Android demande l'accord de l'utilisateur.
                Manifest.permission.POST_NOTIFICATIONS,
                // Les passages confiés à Android : savoir s'il y a du réseau, tenir le temps d'un passage, reprendre après un redémarrage.
                Manifest.permission.ACCESS_NETWORK_STATE, Manifest.permission.WAKE_LOCK, Manifest.permission.RECEIVE_BOOT_COMPLETED,
            ),
            permissions.toSet(),
        )
        // Pas de service permanent : la permission amenée par la bibliothèque est retirée.
        assertFalse(Manifest.permission.FOREGROUND_SERVICE in permissions)
    }

    @Test
    fun `au premier lancement, un passage par semaine est confie a Android`() {
        val prevus = WorkManager.getInstance(regle.activity).getWorkInfosForUniqueWork("passage").get()
        assertEquals(1, prevus.size)
        assertEquals(TimeUnit.DAYS.toMillis(7), prevus.single().periodicityInfo?.repeatIntervalMillis)
        assertEquals(NetworkType.CONNECTED, prevus.single().constraints.requiredNetworkType)
    }

    @Test
    fun `l'app refuse toute liaison non chiffree et n'est pas sauvegardee`() {
        val infos = regle.activity.applicationInfo
        assertFalse(infos.flags and android.content.pm.ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC != 0)
        assertFalse(infos.flags and android.content.pm.ApplicationInfo.FLAG_ALLOW_BACKUP != 0)
    }
}
