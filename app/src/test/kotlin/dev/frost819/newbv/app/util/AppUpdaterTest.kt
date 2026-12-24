package dev.frost819.newbv.app.util

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** [AppUpdater.compareVersions] 嘅單元測試。 */
class AppUpdaterTest {
    @Test
    fun `newer patch is greater`() {
        assertThat(AppUpdater.compareVersions("2.0.1", "2.0")).isGreaterThan(0)
    }

    @Test
    fun `same version with trailing zero is equal`() {
        assertThat(AppUpdater.compareVersions("2.0.0", "2.0")).isEqualTo(0)
    }

    @Test
    fun `older version is smaller`() {
        assertThat(AppUpdater.compareVersions("1.9", "2.0")).isLessThan(0)
    }

    @Test
    fun `numbers compare as numbers not text`() {
        assertThat(AppUpdater.compareVersions("2.10", "2.9")).isGreaterThan(0)
    }

    @Test
    fun `uppercase V prefix is stripped`() {
        assertThat(AppUpdater.compareVersions("V2.1", "v2.0")).isGreaterThan(0)
    }

    @Test
    fun `release is greater than prerelease of same version`() {
        assertThat(AppUpdater.compareVersions("2.1", "2.1-beta1")).isGreaterThan(0)
        assertThat(AppUpdater.compareVersions("2.1-beta1", "2.1")).isLessThan(0)
    }

    @Test
    fun `automatic and manual checks share one prompt`() {
        val update = AppUpdater.Result.Available("9.9", "https://example.com/a", "")
        AppUpdater.offer(update)
        AppUpdater.offer(update.copy())
        assertThat(AppUpdater.prompt.value).isEqualTo(update)
        AppUpdater.closePrompt()
        assertThat(AppUpdater.prompt.value).isNull()
    }
}
