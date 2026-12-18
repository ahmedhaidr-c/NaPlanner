package com.naplanner.app.data.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.naplanner.app.NaPlannerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Re-arms every alarm after a device reboot, an app update
 * (MY_PACKAGE_REPLACED) or a clock/timezone change — all of which wipe
 * scheduled alarms.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val interesting = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        if (!interesting) return
        val pending = goAsync()
        val app = context.applicationContext as? NaPlannerApp
        if (app == null) {
            pending.finish()
            return
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = app.container
                container.alarmScheduler.rescheduleAll()
                com.naplanner.app.data.work.WorkScheduler.enqueue(context)
            } catch (e: Exception) {
                // A failing reschedule must never crash the app at boot.
            } finally {
                pending.finish()
            }
        }
    }
}
