package com.myuiu.app

import android.app.Application
import com.myuiu.AppGraph
import com.myuiu.platform.AndroidPlatform

class MyUiuApplication : Application() {
    /** One app-wide object graph, shared by every screen. */
    val graph: AppGraph by lazy { AppGraph(AndroidPlatform(this)) }
}
