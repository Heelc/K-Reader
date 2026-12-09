package io.legado.app.feature.reader.platform

import android.graphics.Canvas
import splitties.init.appCtx
import timber.log.Timber

internal object IReaderCanvasConfig {
    private val methods = runCatching {
        val getConfig = Class.forName("android.eink.api.EinkAPI")
            .getMethod("getAppConfig", String::class.java)
        getConfig to Canvas::class.java.getMethod("setAppConfig", getConfig.returnType)
    }.getOrNull()

    // 掌阅的记录画布会复用上次的描边状态。像系统 View 一样，在录制页面时应用当前配置。
    fun applyTo(canvas: Canvas) {
        val (getConfig, setConfig) = methods ?: return
        try {
            val config = getConfig.invoke(null, appCtx.packageName) ?: return
            setConfig.invoke(canvas, config)
        } catch (error: ReflectiveOperationException) {
            Timber.w(error, "无法同步掌阅画布的应用显示配置")
        }
    }
}
