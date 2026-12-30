package io.github.auborddulit.magnumpa.passage

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.auborddulit.magnumpa.Preferences
import io.github.auborddulit.magnumpa.Rythme
import io.github.auborddulit.magnumpa.coffre.CoffreFort
import io.github.auborddulit.magnumpa.ia.Assistant
import io.github.auborddulit.magnumpa.taches.Enquete
import io.github.auborddulit.magnumpa.taches.Stock
import io.github.auborddulit.magnumpa.taches.Suivis
import io.github.auborddulit.magnumpa.taches.Tournee
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Les passages automatiques, confiés à Android : pas de service permanent. Un par semaine au départ,
 * le lundi vers midi ; réglable à un par jour, ou aucun. Repris de John McClean.
 */
class Passages(private val contexte: Context, private val preferences: Preferences = Preferences(contexte)) {

    /** Prévoit les passages s'ils ne le sont pas déjà. « Seulement à la main » : aucun n'est prévu. */
    fun assurer() = prevoir(ExistingPeriodicWorkPolicy.KEEP)

    /** Repart de zéro : le rythme, le jour ou l'heure a changé. */
    fun relancer() = prevoir(ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE)

    private fun prevoir(regle: ExistingPeriodicWorkPolicy) {
        val travaux = WorkManager.getInstance(contexte)
        val demande = demande()
        if (demande == null) travaux.cancelUniqueWork(NOM) else travaux.enqueueUniquePeriodicWork(NOM, regle, demande)
    }

    internal fun demande(maintenant: ZonedDateTime = ZonedDateTime.now()): PeriodicWorkRequest? {
        val premier = prochain(preferences.rythme, preferences.jour, preferences.heure, maintenant) ?: return null
        return PeriodicWorkRequestBuilder<Passage>(if (preferences.rythme == Rythme.JOUR) 1L else 7L, TimeUnit.DAYS)
            .setInitialDelay(Duration.between(maintenant, premier).toMinutes().coerceAtLeast(1), TimeUnit.MINUTES)
            // Sans réseau, Android attend qu'il revienne.
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            // Après un échec : 15 min, puis 30 min, 1 h, 2 h… de plus en plus longtemps.
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
    }

    companion object {
        private const val NOM = "passage"
        /** Après tant d'essais ratés d'affilée, j'arrête pour cette fois et je le dis. */
        const val ESSAIS = 4

        /** Le prochain passage prévu après [maintenant], ou null s'il n'y en a pas (« seulement à la main »). */
        fun prochain(rythme: Rythme, jour: DayOfWeek, heure: Int, maintenant: ZonedDateTime): ZonedDateTime? {
            val aujourdhui = maintenant.toLocalDate().atTime(heure, 0).atZone(maintenant.zone)
            return when (rythme) {
                Rythme.MAIN -> null
                Rythme.JOUR -> if (aujourdhui > maintenant) aujourdhui else aujourdhui.plusDays(1)
                Rythme.SEMAINE -> aujourdhui.with(TemporalAdjusters.nextOrSame(jour)).let { if (it > maintenant) it else it.plusWeeks(1) }
            }
        }
    }
}

/** Un passage, app ouverte ou fermée. Android le relance plus tard, de plus en plus tard, s'il échoue. */
class Passage(contexte: Context, parametres: WorkerParameters) : CoroutineWorker(contexte, parametres) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val verrou = Verrou.commun
        // Un passage est déjà en cours, lancé à la main : il fait le travail.
        if (!verrou.prendre()) return@withContext Result.success()
        val fin = try {
            val app = applicationContext
            val coffre = CoffreFort(app)
            val preferences = Preferences(app)
            val suivis = Suivis.duTelephone(app)
            Ronde(Tournee(coffre, Stock.duTelephone(app)), Enquete(coffre, suivis, periode = { preferences.periode }), suivis, Assistant.duTelephone(app), preferences).passer()
        } finally {
            verrou.rendre()
            verrou.faits.value += 1
        }
        suite(fin, runAttemptCount, Rappel(applicationContext))
    }

    internal companion object {
        /** Ce qu'Android doit faire ensuite, et ce qui est dit à l'utilisateur. [essais] : ceux déjà ratés pour ce passage. */
        fun suite(fin: Fin, essais: Int, rappel: Rappel): Result = when (fin) {
            is Fin.Fait -> { rappel.attendent(fin.questions, fin.brouillons); Result.success() }
            Fin.PasPret -> Result.success()
            Fin.Bloque -> { rappel.bloque(); Result.success() }
            // Une panne passagère : on réessaie en silence, puis on le dit et on attend le passage suivant.
            Fin.PlusTard -> if (essais + 1 < Passages.ESSAIS) Result.retry() else { rappel.bloque(); Result.success() }
        }
    }
}
