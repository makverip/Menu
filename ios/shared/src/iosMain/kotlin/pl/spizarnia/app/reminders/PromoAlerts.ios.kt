package pl.spizarnia.app.reminders

import android.content.Context

const val EXTRA_OPEN_PROMOS = "pl.spizarnia.app.OPEN_PROMOS"
const val EXTRA_PROMOS_STORE_ID = "pl.spizarnia.app.PROMOS_STORE_ID"

/**
 * iOS runs no background code at a fixed hour without a push server, so daily store promo alerts
 * are offered on Android only.
 */
object PromoAlertScheduler {
  val isSupported: Boolean get() = false

  @Suppress("UNUSED_PARAMETER")
  fun apply(context: Context, enabled: Boolean, hour: Int, replace: Boolean) = Unit

  @Suppress("UNUSED_PARAMETER")
  fun canPost(context: Context): Boolean = false
}
