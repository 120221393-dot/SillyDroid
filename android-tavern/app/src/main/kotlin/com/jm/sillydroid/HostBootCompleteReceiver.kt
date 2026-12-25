package com.jm.sillydroid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.jm.sillydroid.data.runtime.StartupCoordinatorService

/**
 * 开机后拉起启动协调服务，让酒馆本地服务在设备重启后自动恢复。
 */
class HostBootCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (!action.contains("BOOT", ignoreCase = true)) {
            return
        }
        val startIntent = StartupCoordinatorService.createStartIntent(context, retry = true)
        runCatching { ContextCompat.startForegroundService(context, startIntent) }
    }
}
