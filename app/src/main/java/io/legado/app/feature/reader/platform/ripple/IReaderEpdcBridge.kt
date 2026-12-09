package io.legado.app.feature.reader.platform.ripple

import android.view.Surface
import io.legado.app.feature.reader.core.transition.ripple.IReaderRippleCommand
import timber.log.Timber
import java.lang.reflect.Method

/**
 * 掌阅 SmartOS 固件水波纹桥。
 *
 * 通过反射调用厂商私有类 `android.eink.EPDCDevice`：
 * ```
 * nativePostCommand("next-effect-type <code>")   // 挂上波纹动效
 * setForceNextPostMode(0x01000063)               // 让这次送显按「翻页」处理
 * ```
 *
 * 两条命令职责不同，必须**分开判定**：
 * - `nativePostCommand` 负责波纹往哪动、多快；
 * - `setForceNextPostMode` 负责把这次送显提升为翻页级刷新。
 *
 * 因此 post 失败才禁用整个能力；force 失败只跳过 force，下次翻页继续尝试 ——
 * 否则两台机器上表现会完全不同（看到波纹但没有高质量刷新）。
 *
 * 方法发现策略照 ireader.koplugin 的实测做法：先按已知签名精确查找，
 * 找不到就枚举该类的全部方法按「形状」匹配，因为不同固件的方法名/返回类型并不一致。
 */
internal object IReaderEpdcBridge {

    private const val EPDC_CLASS = "android.eink.EPDCDevice"

    /** 探测结果缓存：null 表示尚未探测。 */
    private var available: Boolean? = null

    /** post 通道失败就永久禁用，避免每帧都崩一次。 */
    private var postFailed = false

    /** force 通道单独标记；失败不牵连 post。 */
    private var forceFailed = false

    private val postCommand: Method? by lazy { resolvePostCommand() }
    private val setForceNextPostMode: Method? by lazy { resolveForceMethod() }

    /** 设备是否具备固件水波纹能力。首次调用做一次反射探测。 */
    val isAvailable: Boolean
        get() {
            available?.let { return it }
            if (postFailed) return false
            val ok = runCatching { postCommand != null }.getOrDefault(false)
            available = ok
            if (!ok) Timber.tag("IReaderEpdc").i("EPDC unavailable on this device")
            return ok
        }

    /** 精确签名优先；找不到就按形状匹配（名字含 post，单 String 参数）。 */
    private fun resolvePostCommand(): Method? = runCatching {
        val clazz = Class.forName(EPDC_CLASS)
        runCatching { clazz.getMethod("nativePostCommand", String::class.java) }.getOrNull()
            ?: findPostByShape(clazz)
    }.getOrNull()

    /** 精确签名优先；找不到就按形状匹配（名字含 force，单 int 参数）。 */
    private fun resolveForceMethod(): Method? = runCatching {
        val clazz = Class.forName(EPDC_CLASS)
        runCatching { clazz.getMethod("setForceNextPostMode", Integer.TYPE) }.getOrNull()
            ?: findForceByShape(clazz)
    }.getOrNull()

    private fun findPostByShape(clazz: Class<*>): Method? =
        findMethodByShape(clazz, String::class.java) { it.contains("post") }?.also {
            Timber.tag("IReaderEpdc").i("EPDC post method discovered by shape: ${it.name}")
        }

    private fun findForceByShape(clazz: Class<*>): Method? =
        findMethodByShape(clazz, Integer.TYPE) { it.contains("force") }?.also {
            Timber.tag("IReaderEpdc").i("EPDC force method discovered by shape: ${it.name}")
        }

    /** 声明方法优先（私有/隐藏 API），再退回公开方法表。 */
    private fun findMethodByShape(
        clazz: Class<*>,
        paramType: Class<*>,
        nameHint: (String) -> Boolean,
    ): Method? {
        val declared = runCatching { clazz.declaredMethods.toList() }.getOrDefault(emptyList())
        val inherited = runCatching { clazz.methods.toList() }.getOrDefault(emptyList())
        return (declared + inherited).firstOrNull { method ->
            method.parameterTypes.size == 1 &&
                method.parameterTypes[0] == paramType &&
                nameHint(method.name.lowercase())
        }
    }

    /**
     * 为即将送显的下一帧挂上水波纹，并把它提升为翻页级刷新。
     *
     * 必须在**新页内容已经确定、但还没送显**时调用。早一帧会被旧页消耗掉。
     *
     * @param forward true 表示向后翻
     * @param rotation Surface rotation（0..3）
     * @param speed 速度档位
     * @return post 是否成功
     */
    fun preparePageTurn(
        forward: Boolean,
        rotation: Int,
        speed: IReaderRippleCommand.Speed,
    ): Boolean {
        if (!isAvailable || postFailed) return false
        val post = postCommand ?: return false
        val effect = IReaderRippleCommand.effectCode(
            forward = forward,
            rotation = rotation,
            speed = speed,
        )
        val posted = runCatching {
            post.invoke(null, IReaderRippleCommand.postCommand(effect))
            true
        }.getOrElse { error ->
            Timber.tag("IReaderEpdc").w(error, "EPDC post command failed; disabling ripple")
            postFailed = true
            available = false
            false
        }
        if (!posted) return false
        // force 单独兜底：失败只记一次日志，不让 post 的成果作废。
        if (!forceFailed) {
            val force = setForceNextPostMode
            if (force == null) {
                forceFailed = true
                Timber.tag("IReaderEpdc").w(
                    "EPDC setForceNextPostMode not found; ripple plays but refresh may stay partial",
                )
            } else {
                runCatching { force.invoke(null, IReaderRippleCommand.FORCE_NEXT_POST_MODE) }
                    .onFailure { error ->
                        forceFailed = true
                        Timber.tag("IReaderEpdc").w(error, "EPDC force next post mode failed")
                    }
            }
        }
        return true
    }

    /** Surface rotation 转成 0..3 的索引。 */
    fun rotationIndex(surfaceRotation: Int): Int = when (surfaceRotation) {
        Surface.ROTATION_90 -> 1
        Surface.ROTATION_180 -> 2
        Surface.ROTATION_270 -> 3
        else -> 0
    }
}
