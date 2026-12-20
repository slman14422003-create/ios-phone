package com.iosphone.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import com.iosphone.app.data.AppData
import com.iosphone.app.data.AppSettings
import com.iosphone.app.ui.common.dispatchCall
import com.iosuite.core.SuiteBridge

class QuickCallActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val number = intent?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.takeIf { it.isNotBlank() }
        val allowed = number != null &&
            SuiteBridge.verified(this, intent) &&
            checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        if (number != null) {
            if (allowed) {
                AppSettings.init(this)
                AppData.warm(this)
                dispatchCall(this, number, null)
            } else {
                runCatching {
                    startActivity(
                        Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))
                            .setClass(this, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }
        finish()
        overridePendingTransition(0, 0)
    }
}
