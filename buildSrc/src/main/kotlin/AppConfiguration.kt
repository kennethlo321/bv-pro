/**
 * 应用全局配置。
 *
 * 集中管理包名、SDK 版本、版本号等构建配置，
 * 供各模块 build.gradle.kts 引用。
 */
object AppConfiguration {
    const val appId = "dev.frost819.newbv"
    const val applicationId = "com.bvpro"
    /** 自動更新讀呢個 GitHub 倉庫嘅 Release。 */
    const val githubRepo = "kennethlo321/bv-pro"
    const val compileSdk = 36
    const val minSdk = 21
    const val targetSdk = 36

    /** 版本名固定為 2.0，直至正式放上 GitHub 先再改。 */
    const val versionName = "2.0"
    /** 公開版由新歷史開始，加 100 保持高過之前私人版本嘅 versionCode（最高 42）。 */
    val versionCode: Int
        get() = ("git rev-list --count HEAD".exec().toIntOrNull() ?: 1) + 100
}

/**
 * 执行命令并返回去除首尾空白的标准输出。
 *
 * 未安装 git（或命令不存在）时 [Runtime.exec] 会抛 IOException，
 * 此处返回空字符串，让调用方走各自的回退值，而不是让整个构建失败。
 */
fun String.exec(): String =
    runCatching {
        String(Runtime.getRuntime().exec(this).inputStream.readBytes()).trim()
    }.getOrDefault("")
