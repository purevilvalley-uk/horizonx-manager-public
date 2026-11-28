// SPDX-License-Identifier: GPL-3.0-or-later
// Horizon X manager: PHH Superuser backend fork of KernelSU manager

package me.weishu.kernelsu.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.koushikdutta.superuser.HorizonXApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HorizonXApp()
        }
    }
}
