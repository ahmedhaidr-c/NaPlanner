package com.naplanner.app.data.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.naplanner.app.NaPlannerApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Re-arms every alarm after a device reboot. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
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
            } finally {
                pending.finish()
            }
        }
    }
}
