package android.eink

/** 在 JVM 测试里记录阅读器发给掌阅固件的命令。 */
object EPDCDevice {
    val commands = mutableListOf<String>()

    @JvmStatic
    fun nativePostCommand(command: String) {
        commands += command
    }
}
