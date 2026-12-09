package io.legado.app.feature.reader.core.transition.ripple

/**
 * 掌阅 SmartOS 水波纹翻页的 EPDC 命令编码。
 *
 * 水波纹由**固件**完成，App 只负责在正确的时机、用正确的参数触发它。
 * 本文件只做编码，无 Android 依赖，可直接单测。
 *
 * 取值来源（三份实现交叉验证一致）：
 * - legado 3.0 `IReaderPageH`：`nextDirections = {1,4,2,3}`、`previousDirections = {2,3,1,4}`
 * - Shihon `SmartOsPageTurnEffect`：`ROTATION_90 -> 4/3`、`180 -> 2/1`、`270 -> 3/4`、`else -> 1/2`
 * - ireader.koplugin `epdc.lua`：速度位 `slow=128 / standard=64 / fast=0`，Air3 Pro 实测
 *
 * 横屏（旋转索引 1、3）在 Air3 Pro 上实测需要把两个索引对调，与 koplugin 的做法一致。
 */
object IReaderRippleCommand {

    /** 固件里"下一次送显按翻页处理"的固定值。三份实现一致。 */
    const val FORCE_NEXT_POST_MODE: Int = 0x01000063

    /** 速度位，索引即 [Speed] 的 ordinal（慢 / 标准 / 快）。 */
    private val SPEED_BITS = intArrayOf(0x80, 0x40, 0x00)

    /** 前向方向码，索引 = Surface rotation（0 竖屏 / 1 横屏 / 2 反竖屏 / 3 反横屏）。 */
    private val NEXT_DIRECTIONS = intArrayOf(1, 4, 2, 3)

    /** 后退方向码，索引同上。 */
    private val PREVIOUS_DIRECTIONS = intArrayOf(2, 3, 1, 4)

    enum class Speed {
        SLOW,
        STANDARD,
        FAST;

        companion object {
            fun fromIndex(index: Int): Speed = entries[index.coerceIn(0, entries.lastIndex)]

            /**
             * 阅读器翻页时长（毫秒）折算成固件三档。
             * 阅读器有 4 档（240/300/360/540ms），固件只有 3 档，两档快的合并。
             */
            fun fromDurationMillis(millis: Int): Speed = when {
                millis <= 300 -> FAST
                millis <= 360 -> STANDARD
                else -> SLOW
            }
        }
    }

    /**
     * 计算送显命令里的效果码。
     *
     * @param forward true 表示向后翻（下一页）
     * @param rotation Surface rotation，0..3；超出范围按 0 处理
     * @param speed 速度档位
     */
    fun effectCode(
        forward: Boolean,
        rotation: Int,
        speed: Speed,
    ): Int {
        val index = rotation and 0x3
        val direction = if (forward) NEXT_DIRECTIONS[index] else PREVIOUS_DIRECTIONS[index]
        return direction or SPEED_BITS[speed.ordinal]
    }

    /** 拼成 EPDC 命令行。 */
    fun postCommand(effectCode: Int): String = "next-effect-type $effectCode"
}
