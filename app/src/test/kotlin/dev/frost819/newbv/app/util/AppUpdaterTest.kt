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
}
