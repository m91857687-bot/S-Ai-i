package com.sai.app

import android.app.Application
import com.sai.app.core.config.GatewayConfig
import com.sai.app.data.auth.SupabaseProvider

class SAIApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        GatewayConfig.init(this)
        SupabaseProvider.init(this)
    }
}
