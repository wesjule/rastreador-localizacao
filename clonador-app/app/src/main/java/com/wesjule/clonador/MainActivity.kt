package com.wesjule.clonador

import android.app.Activity
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.CrossProfileApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.UserManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

/**
 * Tela única com dois modos:
 *  - Fora do espaço de clones: cria o espaço ou abre o Clonador lá dentro.
 *  - Dentro do espaço de clones: lista os apps do celular e clona/abre/remove.
 */
class MainActivity : Activity() {

    private val dpm by lazy { getSystemService(DevicePolicyManager::class.java) }
    private val noEspacoDeClones get() = dpm.isProfileOwnerApp(packageName)

    private lateinit var raiz: LinearLayout
    private val adapter = AppsAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        raiz = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(8))
        }
        setContentView(raiz)
        if (noEspacoDeClones) AdminReceiver.ativarEspaco(this)
    }

    override fun onResume() {
        super.onResume()
        montarTela()
    }

    // ---------------------------------------------------------------- telas

    private fun montarTela() {
        raiz.removeAllViews()
        if (noEspacoDeClones) telaDentroDoEspaco() else telaPrincipal()
    }

    private fun telaPrincipal() {
        title = "Clonador de Apps"
        val cpa = getSystemService(CrossProfileApps::class.java)
        val espacos = cpa.targetUserProfiles

        if (espacos.isNotEmpty()) {
            texto(
                "✅ Seu espaço de clones está pronto.\n\n" +
                    "Toque no botão abaixo para escolher quais apps clonar.\n\n" +
                    "Os apps clonados aparecem na gaveta de aplicativos, na aba " +
                    "\"Trabalho\", com um ícone de maleta 💼. Cada clone tem conta e " +
                    "dados separados do original."
            )
            botao("Escolher apps para clonar") {
                cpa.startMainActivity(ComponentName(this, MainActivity::class.java), espacos[0])
            }
            return
        }

        val outrosPerfis = getSystemService(UserManager::class.java).userProfiles.size > 1
        if (outrosPerfis) {
            texto(
                "⚠️ Este celular já tem um perfil de trabalho (de outro app ou da empresa). " +
                    "O Android só permite um. Remova-o em Configurações > Contas > " +
                    "Perfil de trabalho e volte aqui."
            )
            return
        }

        texto(
            "Este app cria um \"espaço de clones\" no seu celular, usando um recurso " +
                "oficial do Android (perfil de trabalho).\n\n" +
                "Dentro dele você instala uma segunda cópia de qualquer app (WhatsApp, " +
                "Instagram, etc.) para usar com outra conta.\n\n" +
                "Toque em \"Criar espaço de clones\" e siga as telas do Android. " +
                "Se ele mencionar \"organização\" ou \"administrador\", pode continuar: " +
                "quem administra o espaço é este app, no seu celular. Nada é enviado " +
                "para fora."
        )
        botao("Criar espaço de clones") { criarEspaco() }
    }

    private fun telaDentroDoEspaco() {
        title = "Clonador 💼 (espaço de clones)"
        texto(
            "Toque em CLONAR para criar a cópia de um app. Depois abra o clone pela aba " +
                "\"Trabalho\" da gaveta de apps (ícone com maleta 💼) ou pelo botão ABRIR."
        )
        val carregando = ProgressBar(this)
        raiz.addView(carregando)
        val lista = ListView(this).apply { adapter = this@MainActivity.adapter }
        raiz.addView(lista, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        botao("Apagar espaço de clones") { confirmarApagarEspaco() }

        thread {
            val apps = carregarApps()
            runOnUiThread {
                carregando.visibility = View.GONE
                adapter.apps = apps
                adapter.notifyDataSetChanged()
            }
        }
    }

    // ---------------------------------------------------------------- ações

    private fun criarEspaco() {
        val acao = DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE
        if (!dpm.isProvisioningAllowed(acao)) {
            aviso("O Android não permitiu criar o espaço de clones neste celular.")
            return
        }
        val intent = Intent(acao)
            .putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                AdminReceiver.componente(this)
            )
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, REQ_CRIAR)
        } catch (e: Exception) {
            aviso("Não foi possível abrir a criação do espaço: ${e.message}")
        }
    }

    @Deprecated("API antiga, suficiente aqui")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CRIAR) {
            if (resultCode == RESULT_OK) {
                aviso("Espaço de clones criado! Agora toque em \"Escolher apps para clonar\".")
            } else {
                aviso("A criação do espaço foi cancelada.")
            }
            montarTela()
        }
    }

    private fun clonar(app: AppInfo) {
        val ok = try {
            dpm.installExistingPackage(AdminReceiver.componente(this), app.pacote)
        } catch (e: Exception) {
            false
        }
        aviso(if (ok) "${app.nome} clonado! 💼" else "Não foi possível clonar ${app.nome}.")
        montarTela()
    }

    private fun abrir(app: AppInfo) {
        val intent = packageManager.getLaunchIntentForPackage(app.pacote)
        if (intent == null) aviso("Esse app não tem tela para abrir.") else startActivity(intent)
    }

    private fun removerClone(app: AppInfo) {
        // Remove apenas a cópia do espaço de clones; o app original continua.
        startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pacote}")))
    }

    private fun confirmarApagarEspaco() {
        AlertDialog.Builder(this)
            .setTitle("Apagar espaço de clones?")
            .setMessage("Todos os apps clonados e os dados deles serão apagados. Os apps originais não são afetados.")
            .setPositiveButton("Apagar") { _, _ -> dpm.wipeData(0) }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------------------------------------------------------- dados

    class AppInfo(val pacote: String, val nome: String, val icone: Drawable?, val clonado: Boolean)

    @Suppress("DEPRECATION")
    private fun carregarApps(): List<AppInfo> {
        val pm = packageManager
        // MATCH_UNINSTALLED_PACKAGES: enxerga também os apps instalados só no perfil principal.
        return pm.getInstalledApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES)
            .filter { ai ->
                ai.packageName != packageName &&
                    (ai.flags and ApplicationInfo.FLAG_SYSTEM == 0 ||
                        ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0)
            }
            .mapNotNull { ai ->
                try {
                    AppInfo(
                        pacote = ai.packageName,
                        nome = ai.loadLabel(pm).toString(),
                        icone = runCatching { ai.loadIcon(pm) }.getOrNull(),
                        clonado = ai.flags and ApplicationInfo.FLAG_INSTALLED != 0
                    )
                } catch (e: Exception) {
                    null
                }
            }
            .sortedWith(compareBy({ !it.clonado }, { it.nome.lowercase() }))
    }

    inner class AppsAdapter : BaseAdapter() {
        var apps: List<AppInfo> = emptyList()

        override fun getCount() = apps.size
        override fun getItem(position: Int) = apps[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val app = apps[position]
            val linha = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(6), 0, dp(6))
            }
            linha.addView(ImageView(this@MainActivity).apply {
                setImageDrawable(app.icone)
            }, LinearLayout.LayoutParams(dp(40), dp(40)))

            linha.addView(TextView(this@MainActivity).apply {
                text = if (app.clonado) "${app.nome}\n💼 clonado" else app.nome
                textSize = 15f
                setTextColor(Color.BLACK)
                setPadding(dp(12), 0, dp(8), 0)
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            if (app.clonado) {
                linha.addView(botaoPequeno("Abrir") { abrir(app) })
                linha.addView(botaoPequeno("Remover") { removerClone(app) })
            } else {
                linha.addView(botaoPequeno("Clonar") { clonar(app) })
            }
            return linha
        }
    }

    // ---------------------------------------------------------------- ajudas de UI

    private fun texto(t: String) {
        raiz.addView(TextView(this).apply {
            text = t
            textSize = 16f
            setTextColor(Color.DKGRAY)
            setPadding(0, 0, 0, dp(16))
        })
    }

    private fun botao(t: String, acao: () -> Unit) {
        raiz.addView(Button(this).apply {
            text = t
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { acao() }
        })
    }

    private fun botaoPequeno(t: String, acao: () -> Unit) = Button(this).apply {
        text = t
        textSize = 12f
        isFocusable = false // mantém a lista rolável/clicável
        setOnClickListener { acao() }
    }

    private fun aviso(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val REQ_CRIAR = 1
    }
}
