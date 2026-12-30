package com.rotationcontrol.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.rotationcontrol.app.data.RotationPrefs
import com.rotationcontrol.app.service.RotationService

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val prefs = RotationPrefs(context)
        if (prefs.startOnBoot && prefs.serviceEnabled) {
            RotationService.start(context)
        }
    }
}
