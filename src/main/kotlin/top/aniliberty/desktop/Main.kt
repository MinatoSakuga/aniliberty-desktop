package top.aniliberty.desktop

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import top.aniliberty.desktop.data.LocalStore
import top.aniliberty.desktop.data.Network
import top.aniliberty.desktop.data.Repository
import top.aniliberty.desktop.ui.App
import top.aniliberty.desktop.ui.AppTheme
import java.io.File

fun main() {
    val dataDir = File("data").absoluteFile.apply { mkdirs() }
    val store = LocalStore(dataDir)
    val api = Network.create(dataDir)
    val repo = Repository(api, store)
    repo.start()

    application {
        val windowState = rememberWindowState(width = 1360.dp, height = 800.dp, position = WindowPosition(Alignment.Center))
        Window(
            onCloseRequest = ::exitApplication,
            title = "AniLiberty",
            state = windowState,
        ) {
            AppTheme {
                App(repo, toggleFullscreen = {
                    windowState.placement =
                        if (windowState.placement == androidx.compose.ui.window.WindowPlacement.Fullscreen)
                            androidx.compose.ui.window.WindowPlacement.Floating
                        else androidx.compose.ui.window.WindowPlacement.Fullscreen
                })
            }
        }
    }
}
