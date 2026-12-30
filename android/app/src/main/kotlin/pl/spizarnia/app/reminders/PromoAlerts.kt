package pl.spizarnia.app.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import pl.spizarnia.app.MainActivity
import pl.spizarnia.app.R
import pl.spizarnia.app.data.LiveCatalogSync
import pl.spizarnia.app.data.SeedCatalog
import pl.spizarnia.app.data.SpizarniaDatabase
import pl.spizarnia.app.data.keepingUnread
import pl.spizarnia.app.domain.LoyaltyCards
import pl.spizarnia.app.domain.PantryCheckup
import pl.spizarnia.app.domain.PromoAlertPicker
import pl.spizarnia.app.domain.PushPolicy
import pl.spizarnia.app.model.AppLanguage
import pl.spizarnia.app.ui.i18n.stringsFor

/** Intent extras: the promo notification was tapped, so the app opens on the Promos tab for that chain. */
const val EXTRA_OPEN_PROMOS = "pl.spizarnia.app.OPEN_PROMOS"
const val EXTRA_PROMOS_STORE_ID = "pl.spizarnia.app.PROMOS_STORE_ID"

private const val CHANNEL_ID = "promo_alerts"
// 4101 is cooking timers, 4102 is pantry check-up.
private const val NOTIFICATION_ID = 4103
private const val WORK_NAME = "promo_alerts_next"
private const val KEY_SWITCHES_MARK = "promo_switches_mark"
private const val KEY_PROMO_FEED_FORMAT = "promo_feed_format"
private const val KEY_STORES_WITHOUT_CARD = "stores_without_loyalty_card"
private const val REFRESH_INTERVAL_MS = 3L * 60 * 60 * 1000

/** Schedules (or cancels) the daily background check for new store promotions. */
object PromoAlertScheduler {

  val isSupported: Boolean get() = true

  fun apply(context: Context, enabled: Boolean, hour: Int, replace: Boolean) {
    val work = WorkManager.getInstance(context)
    if (!enabled) {
      work.cancelUniqueWork(WORK_NAME)
      return
    }
    enqueue(context, hour, if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP)
  }

  internal fun scheduleNext(context: Context, hour: Int) =
    enqueue(context, hour, ExistingWorkPolicy.APPEND_OR_REPLACE)

  private fun enqueue(context: Context, hour: Int, policy: ExistingWorkPolicy) {
    val constraints = Constraints.Builder()
      .setRequiredNetworkType(NetworkType.CONNECTED)
      .build()
    val request = OneTimeWorkRequestBuilder<PromoAlertWorker>()
      .setConstraints(constraints)
      .setInitialDelay(PushPolicy.delayUntilHour(System.currentTimeMillis(), hour), TimeUnit.MILLISECONDS)
      .build()
    WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, policy, request)
  }

  fun canPost(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 33) return true
    return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
  }
}

/**
 * Checks once a day whether watched stores have new promotions. Personal matches (shopping list,
 * then low pantry items) come first; if none match and the feed already had its baseline recorded,
 * notifies once that new offers are out so the shopper can browse them.
 */
class PromoAlertWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

  override suspend fun doWork(): Result {
    val context = applicationContext
    val db = SpizarniaDatabase.shared(context)
    if (db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_PUSH, "false") != "true") return Result.success()

    val now = System.currentTimeMillis()
    val hour = db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_HOUR, "")
      .toIntOrNull()?.coerceIn(8, 21) ?: PromoAlertPicker.DEFAULT_HOUR
    PromoAlertScheduler.scheduleNext(context, hour)

    if (!PromoAlertScheduler.canPost(context)) return Result.success()
    if (!PushPolicy.isAround(now, hour)) return Result.success()

    // Refresh promos from the server when the short mark changed or the cache is older than 3 hours.
    val liveCatalog = LiveCatalogSync()
    val storedFormat = db.getSetting(KEY_PROMO_FEED_FORMAT, "")
    val lastSync = db.getSetting(SpizarniaDatabase.KEY_LAST_PROMO_SYNC, "0").toLongOrNull() ?: 0L
    val knownMark = db.getSetting(KEY_SWITCHES_MARK, "")
    val freshMark = liveCatalog.fetchSwitchesMark()
    val shouldFetch = storedFormat != LiveCatalogSync.PROMO_FEED_FORMAT ||
      now - lastSync > REFRESH_INTERVAL_MS ||
      (freshMark != null && freshMark != knownMark)

    if (shouldFetch) {
      val answer = liveCatalog.fetchLivePolishPromos()
      if (answer != null) {
        val merged = answer.keepingUnread(db.loadPromos())
        db.replacePromos(merged.promos)
        db.saveStoreFeeds(merged.stores)
        db.setSetting(SpizarniaDatabase.KEY_LAST_PROMO_SYNC, now.toString())
        db.setSetting(KEY_PROMO_FEED_FORMAT, LiveCatalogSync.PROMO_FEED_FORMAT)
        if (answer.switchesMark.isNotBlank()) {
          db.setSetting(KEY_SWITCHES_MARK, answer.switchesMark)
        }
      }
    }

    val storesWithoutCard = PromoAlertPicker.parseIdSet(db.getSetting(KEY_STORES_WITHOUT_CARD, ""))
    val activePromos = LoyaltyCards.mark(
      LiveCatalogSync.offersOn(db.loadPromos(), LiveCatalogSync.today()),
      storesWithoutCard
    )
    if (activePromos.isEmpty()) return Result.success()

    val selectedStore = db.getSetting(SpizarniaDatabase.KEY_SELECTED_STORE, "lidl")
    val watchedStores = PromoAlertPicker.parseIdSet(db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_STORES, ""))
      .ifEmpty { setOf(selectedStore) }

    val seenIds = PromoAlertPicker.parseIdSet(db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_SEEN_IDS, ""))
    val bootstrapped = db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_SEEN_INIT, "false") == "true"
    val lastAlertAt = db.getSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_LAST_AT, "0").toLongOrNull() ?: 0L

    val pantry = db.loadPantry()
    val shopping = db.loadShopping()
    val household = db.getSetting(SpizarniaDatabase.KEY_HOUSEHOLD_SIZE, "")
      .toIntOrNull()?.coerceIn(1, 5) ?: PantryCheckup.BASELINE_HOUSEHOLD
    val catalogById = SeedCatalog.ingredients.associateBy { it.id }
    val dueIds = PantryCheckup.due(pantry, now, household, catalogById, db.loadUsage())
      .mapTo(HashSet()) { it.item.id }

    val pick = PromoAlertPicker.pick(
      promos = activePromos,
      watchedStoreIds = watchedStores,
      seenPromoIds = seenIds,
      shopping = shopping,
      pantry = pantry,
      duePantryIds = dueIds,
      catalog = catalogById,
      now = now,
      lastAlertAt = lastAlertAt,
      allowGeneralFallback = bootstrapped
    )

    if (pick != null) {
      val lang = AppLanguage.fromCode(db.getSetting(SpizarniaDatabase.KEY_LANGUAGE, "uk"))
      val (title, body) = PromoAlertPicker.formatText(pick, lang, SeedCatalog.stores)
      show(context, lang, title, body, PromoAlertPicker.targetStoreId(pick))
      db.setSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_LAST_AT, now.toString())
    }

    val allFeedIds = activePromos.mapTo(HashSet()) { it.id }
    val watchedFeedIds = activePromos.filter { it.storeId in watchedStores }.map { it.id }
    val pruned = PromoAlertPicker.pruneSeenIds(seenIds + watchedFeedIds, allFeedIds)
    db.setSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_SEEN_IDS, PromoAlertPicker.encodeIdSet(pruned))
    if (!bootstrapped) db.setSetting(SpizarniaDatabase.KEY_PROMO_ALERTS_SEEN_INIT, "true")

    return Result.success()
  }

  private fun show(context: Context, lang: AppLanguage, title: String, body: String, storeId: String) {
    val str = stringsFor(lang)
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) {
      manager.createNotificationChannel(
        NotificationChannel(CHANNEL_ID, str.promoAlertsChannelName, NotificationManager.IMPORTANCE_DEFAULT)
      )
    }
    val open = PendingIntent.getActivity(
      context,
      1,
      Intent(context, MainActivity::class.java)
        .putExtra(EXTRA_OPEN_PROMOS, true)
        .putExtra(EXTRA_PROMOS_STORE_ID, storeId)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_pantry)
      .setContentTitle(title)
      .setContentText(body)
      .setStyle(NotificationCompat.BigTextStyle().bigText(body))
      .setContentIntent(open)
      .setAutoCancel(true)
      .setOnlyAlertOnce(true)
      .build()
    manager.notify(NOTIFICATION_ID, notification)
  }
}
