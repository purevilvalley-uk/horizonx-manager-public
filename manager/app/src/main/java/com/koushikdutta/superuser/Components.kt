// SPDX-License-Identifier: GPL-3.0-or-later
// Horizon X manager: PHH Superuser backend fork of KernelSU manager

package com.koushikdutta.superuser

import android.app.Activity
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import me.weishu.kernelsu.R

class SuApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        PhhBackend.ensure(this)
    }
}

private fun forwardRequest(context: Context, intent: Intent) {
    val forward = Intent(context, me.weishu.kernelsu.ui.MainActivity::class.java)
    forward.putExtras(intent)
    forward.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    context.startActivity(forward)
}

/** Launch entry used by the patched PHH daemon for an interactive request. */
class RequestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        forwardRequest(this, intent)
        finish()
    }
}

/** Daemon notification tap target. */
class NotifyActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        forwardRequest(this, intent)
        finish()
    }
}

/** Compatibility alias kept for the patched daemon. */
class MultitaskSuRequestActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        forwardRequest(this, intent)
        finish()
    }
}

class SuReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                PhhBackend.ensure(context, forceRefresh = true)
                return
            }
        }

        val action = intent.getStringExtra("action") ?: return
        val uid = intent.getIntExtra(
            "uid",
            intent.getIntExtra("caller_uid", -1)
        )
        val desiredUid = intent.getIntExtra("desired_uid", -1)
        if (uid < 0 || desiredUid < 0) return
        val fromName = intent.getStringExtra("from_name") ?: "Unknown app"
        val toName = intent.getStringExtra("desired_name") ?: "root"

        PhhBackend.decide(
            context,
            RootRequest(
                fromName = fromName,
                toName = toName,
                command = intent.getStringExtra("command") ?: "",
                fromUid = uid,
                toUid = desiredUid,
                socketPath = ""
            ),
            action.equals("allow", ignoreCase = true),
            false
        )

        val granted = action.equals("allow", ignoreCase = true)
        val message = context.getString(
            if (granted) R.string.horizonx_granted else R.string.horizonx_denied,
            fromName
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "horizonx_root"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    context.getString(R.string.horizonx_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        builder.setContentTitle(context.getString(R.string.horizonx_request_title))
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
        manager.notify(4545, builder.build())
    }
}
