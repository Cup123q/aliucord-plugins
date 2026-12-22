package com.github.cup123q

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.aliucord.Http
import com.aliucord.Utils
import com.aliucord.annotations.AliucordPlugin
import com.aliucord.api.CommandsAPI
import com.aliucord.entities.Plugin
import com.aliucord.fragments.InputDialog
import com.aliucord.patcher.*
import com.discord.api.commands.ApplicationCommandType
import com.discord.utilities.color.ColorCompat
import com.discord.widgets.chat.list.actions.WidgetChatListActions
import com.lytefast.flexinput.R
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

private const val CHAVE = "pendentes"
private const val TEMPO_MAXIMO = 7L * 24 * 60 * 60 * 1000

@AliucordPlugin(requiresRestart = false)
@Suppress("unused")
class ApagarDepois : Plugin() {
    private var agenda: ScheduledExecutorService? = null
    private val opcaoId = View.generateViewId()

    override fun start(context: Context) {
        agenda = Executors.newScheduledThreadPool(2)

        // Retoma o que ficou pendente quando o app foi fechado
        lerPendentes().forEach { (chave, horario) -> agendar(chave, horario) }

        registrarComando()
        adicionarOpcaoNoMenu()
    }

    override fun stop(context: Context) {
        patcher.unpatchAll()
        commands.unregisterAll()
        agenda?.shutdownNow()
        agenda = null
    }

    // /temp tempo:1s mensagem:oi
    private fun registrarComando() {
        commands.registerCommand(
            "temp",
            "Envia uma mensagem que se apaga sozinha",
            listOf(
                Utils.createCommandOption(
                    ApplicationCommandType.STRING,
                    "tempo",
                    "Ex.: 1s, 500ms, 5m, 2h",
                    required = true,
                ),
                Utils.createCommandOption(
                    ApplicationCommandType.STRING,
                    "mensagem",
                    "Texto a enviar",
                    required = true,
                ),
            ),
        ) { ctx ->
            val tempo = lerTempo(ctx.getRequiredString("tempo"))
            if (tempo == null) {
                CommandsAPI.CommandResult("Tempo inválido. Use 500ms, 1s, 5m, 2h ou 1d (máximo 7d).", null, false)
            } else {
                enviar(ctx.channelId, ctx.getRequiredString("mensagem"), tempo)
                CommandsAPI.CommandResult()
            }
        }
    }

    private fun enviar(canal: Long, texto: String, tempo: Long) {
        try {
            val resposta = Http.Request.newDiscordRNRequest("/channels/$canal/messages", "POST")
                .setHeader("Content-Type", "application/json")
                .executeWithBody(JSONObject().put("content", texto).toString())

            if (!resposta.ok()) {
                Utils.showToast("Não foi possível enviar (erro ${resposta.statusCode})")
                return
            }
            val id = JSONObject(resposta.text()).getString("id").toLong()
            programar(canal, id, tempo)
        } catch (e: Throwable) {
            logger.error("Falha ao enviar", e)
            Utils.showToast("Falha ao enviar a mensagem")
        }
    }

    // Segurar uma mensagem sua -> "Apagar depois..."
    private fun adicionarOpcaoNoMenu() {
        patcher.after<WidgetChatListActions>(
            "configureUI",
            WidgetChatListActions.Model::class.java,
        ) { param ->
            val model = param.args[0] as WidgetChatListActions.Model
            val layout = (requireView() as ViewGroup).getChildAt(0) as ViewGroup
            val msg = model.message
            val antiga = layout.findViewById<View>(opcaoId)

            if (msg.author.id != model.me.id) {
                antiga?.visibility = View.GONE
                return@after
            }
            if (antiga != null) return@after

            val editar = layout.findViewById<View>(Utils.getResId("dialog_chat_actions_edit", "id"))
            val posicao = if (editar != null) layout.indexOfChild(editar) else layout.childCount

            val canal = msg.channelId
            val id = msg.id
            val opcao = TextView(layout.context, null, 0, R.i.UiKit_Settings_Item_Icon)
            opcao.id = opcaoId
            opcao.text = "Apagar depois..."
            ContextCompat.getDrawable(layout.context, R.e.ic_delete_24dp)?.mutate()?.let { icone ->
                icone.setTint(ColorCompat.getThemedColor(layout.context, R.b.colorInteractiveNormal))
                opcao.setCompoundDrawablesRelativeWithIntrinsicBounds(icone, null, null, null)
            }
            opcao.setOnClickListener {
                perguntarTempo(canal, id)
                dismiss()
            }
            layout.addView(opcao, posicao)
        }
    }

    private fun perguntarTempo(canal: Long, id: Long) {
        val dialogo = InputDialog()
            .setTitle("Apagar depois de quanto tempo?")
            .setDescription("Ex.: 500ms, 1s, 5m, 2h, 1d")
            .setPlaceholderText("1s")

        dialogo.setOnOkListener {
            val tempo = lerTempo(dialogo.input)
            if (tempo == null) {
                Utils.showToast("Tempo inválido")
            } else {
                programar(canal, id, tempo)
                Utils.showToast("A mensagem será apagada")
                dialogo.dismiss()
            }
        }
        dialogo.show(Utils.appActivity.supportFragmentManager, "ApagarDepois")
    }

    /** Converte "1s", "500ms", "5m"... em milissegundos. Sem unidade = segundos. */
    private fun lerTempo(texto: String): Long? {
        val partes = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*([mM][sS]|[sSmMhHdD])?\s*$""")
            .find(texto, 0) ?: return null
        val numero = partes.groupValues[1].replace(',', '.').toDouble()
        val fator = when (partes.groupValues[2]) {
            "ms", "Ms", "mS", "MS" -> 1L
            "m", "M" -> 60_000L
            "h", "H" -> 3_600_000L
            "d", "D" -> 86_400_000L
            else -> 1_000L
        }
        val total = (numero * fator).toLong()
        return if (total in 0..TEMPO_MAXIMO) total else null
    }

    private fun programar(canal: Long, id: Long, tempo: Long) {
        val chave = "$canal:$id"
        val horario = System.currentTimeMillis() + tempo
        salvar(chave, horario)
        agendar(chave, horario)
    }

    private fun agendar(chave: String, horario: Long, tentativa: Int = 1) {
        val espera = maxOf(0L, horario - System.currentTimeMillis())
        agenda?.schedule({ apagar(chave, horario, tentativa) }, espera, TimeUnit.MILLISECONDS)
    }

    private fun apagar(chave: String, horario: Long, tentativa: Int) {
        // Ignora se foi reprogramada para outro horário
        if (lerPendentes()[chave] != horario && tentativa == 1) return

        val (canal, id) = chave.split(":")
        val status = try {
            Http.Request.newDiscordRNRequest("/channels/$canal/messages/$id", "DELETE")
                .execute()
                .statusCode
        } catch (e: Throwable) {
            logger.error("Falha ao apagar", e)
            0
        }

        // 429 = limite de requisições; 0 = sem conexão
        val tentarDeNovo = status == 0 || status == 429 || status >= 500
        if (tentarDeNovo && tentativa < 5) {
            agendar(chave, System.currentTimeMillis() + 2000L * tentativa, tentativa + 1)
            return
        }
        // Sem conexão depois de 5 tentativas: fica salva para a próxima abertura
        if (tentarDeNovo) {
            Utils.showToast("Não consegui apagar a mensagem agora")
            return
        }
        if (status >= 300 && status != 404) Utils.showToast("Erro $status ao apagar a mensagem")
        salvar(chave, null)
    }

    @Synchronized
    private fun lerPendentes(): Map<String, Long> =
        settings.getString(CHAVE, "")
            .split(";")
            .filter { it.contains("=") }
            .associate { it.substringBefore("=") to it.substringAfter("=").toLong() }

    @Synchronized
    private fun salvar(chave: String, horario: Long?) {
        val mapa = lerPendentes().toMutableMap()
        if (horario == null) mapa.remove(chave) else mapa[chave] = horario
        settings.setString(CHAVE, mapa.entries.joinToString(";") { "${it.key}=${it.value}" })
    }
}
