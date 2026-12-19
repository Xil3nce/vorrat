package de.frelina.vorrat.reminder

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import de.frelina.vorrat.data.repo.CategoryTagsBackfill
import java.util.concurrent.TimeUnit

/**
 * Lädt einmalig die OFF-Kategorie-Tags bestehender Produkte nach (siehe [CategoryTagsBackfill]). Wird bei jedem
 * App-Start eingeplant; ohne Kandidaten endet der Lauf sofort ohne Netzwerkzugriff. Netzwerkfehler oder ein
 * Rest über dem Limit pro Lauf → erneuter Versuch mit exponentieller Wartezeit.
 */
@HiltWorker
class CategoryTagsBackfillWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backfill: CategoryTagsBackfill,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (backfill.run()) {
        CategoryTagsBackfill.Outcome.DONE -> Result.success()
        CategoryTagsBackfill.Outcome.RETRY -> Result.retry()
    }

    companion object {
        private const val WORK_NAME = "category_tags_backfill"

        fun schedule(workManager: WorkManager) {
            val request = OneTimeWorkRequestBuilder<CategoryTagsBackfillWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}
