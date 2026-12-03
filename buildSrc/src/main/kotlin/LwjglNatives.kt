/** 根据当前构建机器选择 LWJGL natives 分类器。 */
fun lwjglNativesClassifier(): String {
    val osName = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    val arm = arch.contains("aarch64") || arch == "arm64"
    return when {
        osName.contains("mac") || osName.contains("darwin") ->
            if (arm) "natives-macos-arm64" else "natives-macos"
        osName.contains("win") -> if (arm) "natives-windows-arm64" else "natives-windows"
        else -> if (arm) "natives-linux-arm64" else "natives-linux"
    }
}
