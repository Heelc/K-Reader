package io.legado.app.constant

import androidx.annotation.IntDef

@Suppress("ConstPropertyName")
object PageAnim {

    const val coverPageAnim = 0

    const val slidePageAnim = 1

    const val simulationPageAnim = 2

    const val scrollPageAnim = 3

    const val fadePageAnim = 4
    const val noAnim = 5
    const val iosCurlPageAnim = 6
    const val googleCurlPageAnim = 7
    const val parallaxPageAnim = 8

    /** 掌阅固件水波纹：由 EPDC 在送显时完成，App 不绘制任何东西。 */
    const val ripplePageAnim = 9

    @Target(AnnotationTarget.VALUE_PARAMETER)
    @Retention(AnnotationRetention.SOURCE)
    @IntDef(
        coverPageAnim,
        slidePageAnim,
        simulationPageAnim,
        scrollPageAnim,
        fadePageAnim,
        noAnim,
        iosCurlPageAnim,
        googleCurlPageAnim,
        parallaxPageAnim,
        ripplePageAnim,
    )
    annotation class Anim

    /**
     * 电纸书模式默认把所有动画压成无动画，但**滚动和水波纹**例外：
     * - 滚动：电纸书上的主要阅读方式，压掉反而不可用；
     * - 水波纹：由厂商固件在送显时完成，App 不绘制、对墨水屏零负担。
     */
    fun resolveEffectivePageAnim(configuredPageAnim: Int, eInkGlobalMode: Boolean): Int {
        return if (eInkGlobalMode &&
            configuredPageAnim != scrollPageAnim &&
            configuredPageAnim != ripplePageAnim
        ) {
            noAnim
        } else {
            configuredPageAnim
        }
    }

}
