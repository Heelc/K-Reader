package io.legado.app.ui.book.read

import android.app.Application
import android.eink.EPDCDevice
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import io.legado.app.R
import io.legado.app.domain.model.settings.AppUiConfiguration
import io.legado.app.feature.reader.ReaderCanvasSurface
import io.legado.app.feature.reader.core.gesture.ReaderTapActionGrid
import io.legado.app.feature.reader.core.model.ReaderPage
import io.legado.app.feature.reader.core.model.ReaderPageId
import io.legado.app.feature.reader.core.model.ReaderPageWindow
import io.legado.app.feature.reader.core.transition.ReaderPageTurnSpeed
import io.legado.app.feature.reader.core.transition.ReaderTransitionMode
import io.legado.app.feature.reader.core.transition.ReaderTurnDirection
import io.legado.app.ui.book.read.sheet.GlobalThemePage
import io.legado.app.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import splitties.init.injectAsAppCtx

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35], qualifiers = "zh-rCN-w420dp-h800dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OceanPageTurnTest {
    @get:Rule val compose = createComposeRule()

    @Before fun prepare() {
        RuntimeEnvironment.getApplication().injectAsAppCtx()
        EPDCDevice.commands.clear()
    }

    @Test fun hardwareTurnsUseTheNewModeWithoutReopening() {
        val mode = mutableStateOf(ReaderTransitionMode.COVER)
        val turns = MutableSharedFlow<ReaderTurnDirection>(extraBufferCapacity = 1)
        var index = 1
        fun page(i: Int) = ReaderPage(ReaderPageId(0, i), "章节", "第${i}页", 600, 800, 0f, 800f, emptyList(), i.toLong())
        fun window() = ReaderPageWindow(page(index - 1), page(index), page(index + 1))
        val pages = mutableStateOf(window())
        lateinit var view: View
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(AppUiConfiguration(), applyBackground = false) {
                    view = LocalView.current
                    ReaderCanvasSurface(
                        hostPages = pages.value, redrawRevision = 0, transitionMode = mode.value,
                        pageTurnSpeed = ReaderPageTurnSpeed.Default, backgroundColor = Color.White,
                        backgroundImage = null, backgroundRevision = 0, backgroundImageAlpha = 1f,
                        selectionColor = Color.Gray, textAccentColor = Color.Black, autoPageIndicatorColor = Color.Black,
                        onPreviousPage = { index--; window().also { pages.value = it } },
                        onNextPage = { index++; window().also { pages.value = it } },
                        onPageBoundaryReached = {}, hasNextChapter = { false }, hasPreviousChapter = { false },
                        onToggleMenu = {}, onToggleBookmark = {}, swipeToBookmarkEnabled = false,
                        hasBookmarkOnCurrentPage = { false }, cachedImage = { null }, loadImage = { null },
                        autoPageActive = false, autoPagePaused = false, autoReadSpeedSeconds = 10,
                        isEInkMode = true, onAutoPageStop = {}, onShowSelectionMenu = { _, _, _ -> },
                        onDismissSelectionMenu = {}, onTurnToSelectionPage = { null },
                        onElementClick = { false }, onElementLongPress = { _, _, _ -> false },
                        selectionEnabled = false, selectionHapticsEnabled = false,
                        tapActionGrid = ReaderTapActionGrid.fromLegacyValues(1,1,1,1,1,1,1,1,1),
                        onTapAction = {}, onReaderInteraction = {}, configuredTouchSlopPx = 8,
                        noAnimationScrollPage = false, externalPageTurns = turns, externalSelectionCancels = emptyFlow(),
                        externalSelectionExtensions = emptyFlow(), externalSelections = emptyFlow(),
                        onVisibleBodyTextPositionProvider = {},
                    )
                }
            }
        }
        fun press(direction: ReaderTurnDirection, expectedPage: Int) {
            compose.runOnIdle { assertTrue(turns.tryEmit(direction)) }
            compose.waitForIdle()
            compose.runOnIdle {
                assertEquals(expectedPage, index)
                view.viewTreeObserver.dispatchOnPreDraw()
            }
        }
        compose.runOnIdle { mode.value = ReaderTransitionMode.RIPPLE }
        press(ReaderTurnDirection.NEXT, 2)
        press(ReaderTurnDirection.PREVIOUS, 1)
        assertEquals(listOf("next-effect-type 65", "next-effect-type 66"), EPDCDevice.commands)
        compose.runOnIdle { mode.value = ReaderTransitionMode.COVER }
        press(ReaderTurnDirection.NEXT, 2)
        assertEquals(2, EPDCDevice.commands.size)
    }

    @Test fun themeMenuFollowsTheActiveAnimationSlot() {
        val base = AppUiConfiguration()
        val config = mutableStateOf(base)
        val style = ReadBookStyleConfig(pageAnim = 0, pageAnimEInk = 9)
        val context = RuntimeEnvironment.getApplication()
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(config.value, applyBackground = false) {
                    GlobalThemePage(
                        onToggleDayNight = {}, eyeProtectionEnabled = false, onOpenBgTextConfig = {},
                        onOpenTypographyConfig = {}, onOpenPaddingConfig = {}, onShareLayoutChange = {},
                        onStyleSelect = {}, onIntent = {}, styleConfig = style,
                    )
                }
            }
        }
        fun shows(res: Int) = compose.onNodeWithText(context.getString(res), useUnmergedTree = true).assertExists()
        shows(R.string.page_anim_cover)
        compose.runOnIdle { config.value = base.copy(appShell = base.appShell.copy(eInkGlobalMode = true)) }
        shows(R.string.page_anim_ripple)
        compose.runOnIdle { config.value = base.copy(theme = base.theme.copy(appTheme = "4")) }
        shows(R.string.page_anim_ripple)
        compose.runOnIdle { config.value = base }
        shows(R.string.page_anim_cover)
    }
}
