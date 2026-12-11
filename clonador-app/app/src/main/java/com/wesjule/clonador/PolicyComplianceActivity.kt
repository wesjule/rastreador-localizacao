package com.wesjule.clonador

import android.app.Activity
import android.os.Bundle

/** Chamada dentro do novo espaço ao fim da criação: ativa o espaço. */
class PolicyComplianceActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AdminReceiver.ativarEspaco(this)
        setResult(RESULT_OK)
        finish()
    }
}
