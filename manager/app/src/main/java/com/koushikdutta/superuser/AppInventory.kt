// SPDX-License-Identifier: GPL-3.0-or-later
// Horizon X manager: PHH Superuser backend fork of KernelSU manager

package com.koushikdutta.superuser

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class AppEntry(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
    val icon: ImageBitmap,
    val granted: Boolean
)

object AppInventory {
    fun load(context: Context): List<AppEntry> {
        val packageManager = context.packageManager
        val granted = PhhBackend.grantedUids(context)
        val installed = packageManager.getInstalledPackages(0)
        val result = ArrayList<AppEntry>(installed.size)
        for (info in installed) {
            val packageName = info.packageName ?: continue
            val applicationInfo = try {
                packageManager.getApplicationInfo(packageName, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                continue
            }
            val label = applicationInfo.loadLabel(packageManager)?.toString() ?: packageName
            val isSystem = (applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            result.add(
                AppEntry(
                    packageName = packageName,
                    label = label,
                    uid = applicationInfo.uid,
                    isSystem = isSystem,
                    icon = applicationInfo.loadIcon(packageManager).toImageBitmap(),
                    granted = granted.contains(applicationInfo.uid)
                )
            )
        }
        return result.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    private fun Drawable.toImageBitmap(): ImageBitmap {
        if (this is BitmapDrawable && bitmap != null) return bitmap.asImageBitmap()
        val size = 48
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, size, size)
        draw(canvas)
        return bitmap.asImageBitmap()
    }
}
