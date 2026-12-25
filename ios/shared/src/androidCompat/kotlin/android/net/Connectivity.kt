@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package android.net

import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFRelease
import platform.SystemConfiguration.SCNetworkReachabilityCreateWithName
import platform.SystemConfiguration.SCNetworkReachabilityFlagsVar
import platform.SystemConfiguration.SCNetworkReachabilityGetFlags
import platform.SystemConfiguration.kSCNetworkReachabilityFlagsIsWWAN

object ConnectivityManager {
  /** Mobile data; also when iOS does not say, so that nothing large is fetched by mistake. */
  val isActiveNetworkMetered: Boolean
    get() = memScoped {
      val network = SCNetworkReachabilityCreateWithName(null, "menu-spizarnia.vercel.app") ?: return true
      val flags = alloc<SCNetworkReachabilityFlagsVar>()
      val known = SCNetworkReachabilityGetFlags(network, flags.ptr)
      CFRelease(network)
      !known || flags.value and kSCNetworkReachabilityFlagsIsWWAN != 0u
    }
}
