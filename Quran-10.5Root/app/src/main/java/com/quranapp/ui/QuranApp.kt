package com.quranapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.quranapp.ui.index.SurahIndexScreen
import com.quranapp.ui.reader.QuranReaderScreen
import com.quranapp.ui.reader.ReaderViewModel
import com.quranapp.ui.settings.SettingsScreen
import com.quranapp.ui.theme.QuranTheme
import com.quranapp.ui.tools.MutashabihatScreen
import com.quranapp.ui.tools.SearchScreen

enum class Screen { Index, Reader, Settings, Search, Mutashabihat }

/** تنقّل بسيط بين الشاشات مع زر الرجوع. ViewModel واحد مشترك. */
@Composable
fun QuranApp(vm: ReaderViewModel = viewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val opened by vm.opened.collectAsStateWithLifecycle()
    val dark = s.dark ?: isSystemInDarkTheme()

    var screen by rememberSaveable { mutableStateOf(Screen.Index) }
    val current = if (screen == Screen.Reader && opened == null) Screen.Index else screen

    BackHandler(enabled = current != Screen.Index) { screen = Screen.Index }

    QuranTheme(dark = dark) {
        Crossfade(targetState = current, label = "screen") { sc ->
            when (sc) {
                Screen.Reader -> QuranReaderScreen(vm, onOpenIndex = { screen = Screen.Index })
                Screen.Settings -> SettingsScreen(vm, onBack = { screen = Screen.Index })
                Screen.Search -> SearchScreen(
                    vm, onBack = { screen = Screen.Index },
                    onOpen = { surah, ayah -> vm.openSurah(surah, ayah); screen = Screen.Reader }
                )
                Screen.Mutashabihat -> MutashabihatScreen(
                    vm, onBack = { screen = Screen.Index },
                    onOpen = { surah, ayah -> vm.openSurah(surah, ayah); screen = Screen.Reader }
                )
                Screen.Index -> SurahIndexScreen(
                    vm,
                    onOpen = { surah, ayah -> vm.openSurah(surah, ayah); screen = Screen.Reader },
                    onSettings = { screen = Screen.Settings },
                    onTool = { t -> screen = if (t == "search") Screen.Search else Screen.Mutashabihat }
                )
            }
        }
    }
}
