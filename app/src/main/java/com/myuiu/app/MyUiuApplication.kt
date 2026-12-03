package com.myuiu.app

import android.app.Application
import android.content.Context
import com.myuiu.app.data.AppSettings
import com.myuiu.app.data.CredentialStore

class MyUiuApplication : Application() {
    val credentials: CredentialStore by lazy { CredentialStore(this) }
    val settings: AppSettings by lazy { AppSettings(this) }
}

val Context.app: MyUiuApplication get() = applicationContext as MyUiuApplication
