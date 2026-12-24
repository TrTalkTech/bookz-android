package app.books

import app.books.ui.AppThemeMode
import app.books.ui.resolveReaderCssTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppThemeModeTest {
    @Test
    fun parseDefaultsToSystem() {
        assertThat(AppThemeMode.parse(null)).isEqualTo(AppThemeMode.SYSTEM)
        assertThat(AppThemeMode.parse("")).isEqualTo(AppThemeMode.SYSTEM)
        assertThat(AppThemeMode.parse("nope")).isEqualTo(AppThemeMode.SYSTEM)
    }

    @Test
    fun parseAcceptsAliasesCaseInsensitive() {
        assertThat(AppThemeMode.parse("light")).isEqualTo(AppThemeMode.LIGHT)
        assertThat(AppThemeMode.parse("DARK")).isEqualTo(AppThemeMode.DARK)
        assertThat(AppThemeMode.parse("System")).isEqualTo(AppThemeMode.SYSTEM)
    }

    @Test
    fun resolveFollowsSystemWhenAuto() {
        assertThat(AppThemeMode.SYSTEM.resolveDark(systemDark = true)).isTrue()
        assertThat(AppThemeMode.SYSTEM.resolveDark(systemDark = false)).isFalse()
    }

    @Test
    fun resolveForcesLightAndDark() {
        assertThat(AppThemeMode.LIGHT.resolveDark(systemDark = true)).isFalse()
        assertThat(AppThemeMode.DARK.resolveDark(systemDark = false)).isTrue()
    }

    @Test
    fun readerCssFollowsAppWhenSystem() {
        assertThat(resolveReaderCssTheme("system", appDark = true)).isEqualTo("night")
        assertThat(resolveReaderCssTheme("system", appDark = false)).isEqualTo("day")
        assertThat(resolveReaderCssTheme("unknown", appDark = true)).isEqualTo("night")
    }

    @Test
    fun readerCssKeepsExplicitOverrides() {
        assertThat(resolveReaderCssTheme("sepia", appDark = true)).isEqualTo("sepia")
        assertThat(resolveReaderCssTheme("day", appDark = true)).isEqualTo("day")
        assertThat(resolveReaderCssTheme("night", appDark = false)).isEqualTo("night")
    }
}
