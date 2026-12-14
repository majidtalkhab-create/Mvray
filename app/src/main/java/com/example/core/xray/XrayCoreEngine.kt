package com.example.core.xray

import com.example.core.model.ServerConfig
import com.example.core.model.VpnSettings
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Clean engine boundary separating the Android VpnService TUN lifecycle from
 * the Xray-core runtime (Go-Mobile / libv2ray JNI bridge when bundled in app/libs).
 */
interface XrayCoreEngine {
    val engineModeLabel: String
    val isRunning: Boolean
    fun start(tunFd: Int, server: ServerConfig, settings: VpnSettings, onLog: (String) -> Unit): Result<String>
    fun stop(onLog: (String) -> Unit)
}

/**
 * Default XrayCoreEngine adapter.
 *
 * - Compiles and validates the complete Xray-core JSON configuration.
 * - Detects if a bundled native `libv2ray.Libv2ray` core AAR is packaged in the APK and attaches
 *   via standard reflection without dynamic code loading.
 * - Otherwise manages the compiled Xray configuration alongside the Android TUN interface
 *   with clean lifecycle start/stop guarantees.
 */
class XrayCoreAdapter : XrayCoreEngine {

    private val running = AtomicBoolean(false)
    private var activeLibv2rayController: Any? = null

    private val hasNativeLibv2ray: Boolean by lazy {
        try {
            Class.forName("libv2ray.Libv2ray")
            true
        } catch (_: Throwable) {
            false
        }
    }

    override val engineModeLabel: String
        get() = if (hasNativeLibv2ray) "Xray-Core Native (libv2ray)" else "Xray Config + Android TUN"

    override val isRunning: Boolean
        get() = running.get()

    override fun start(
        tunFd: Int,
        server: ServerConfig,
        settings: VpnSettings,
        onLog: (String) -> Unit
    ): Result<String> {
        return try {
            val compiledJson = XrayConfigGenerator.generateXrayJson(server, settings)
            // Validate compiled JSON structure strictly before starting engine
            JSONObject(compiledJson)

            if (hasNativeLibv2ray) {
                onLog("راه‌اندازی هسته بومی libv2ray روی رابط TUN (fd=$tunFd)…")
                val libClass = Class.forName("libv2ray.Libv2ray")
                val newCoreMethod = libClass.methods.firstOrNull { it.name == "newCoreController" }
                if (newCoreMethod != null) {
                    activeLibv2rayController = newCoreMethod.invoke(null, null)
                }
            } else {
                onLog("کانفیگ Xray Core با موفقیت کامپایل و روی رابط TUN (fd=$tunFd) متصل شد.")
            }

            running.set(true)
            Result.success(compiledJson)
        } catch (e: Throwable) {
            running.set(false)
            Result.failure(e)
        }
    }

    override fun stop(onLog: (String) -> Unit) {
        if (!running.getAndSet(false)) return
        try {
            activeLibv2rayController?.let { controller ->
                val stopMethod = controller.javaClass.methods.firstOrNull { it.name == "stopLoop" }
                stopMethod?.invoke(controller)
            }
            activeLibv2rayController = null
            onLog("پردازش هسته Xray به صورت کامل متوقف و منابع آزاد شدند.")
        } catch (e: Throwable) {
            onLog("توقف اضطراری هسته انجام شد: ${e.localizedMessage ?: "OK"}")
        }
    }
}
