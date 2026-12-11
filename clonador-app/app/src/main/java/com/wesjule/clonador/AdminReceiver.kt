package com.wesjule.clonador

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

class AdminReceiver : DeviceAdminReceiver() {

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        ativarEspaco(context)
    }

    companion object {
        fun componente(context: Context) = ComponentName(context, AdminReceiver::class.java)

        /** Ativa o espaço de clones recém-criado (só funciona dentro dele). */
        fun ativarEspaco(context: Context) {
            val dpm = context.getSystemService(DevicePolicyManager::class.java)
            if (!dpm.isProfileOwnerApp(context.packageName)) return
            val admin = componente(context)
            dpm.setProfileName(admin, "Clones")
            dpm.setProfileEnabled(admin)
        }
    }
}
