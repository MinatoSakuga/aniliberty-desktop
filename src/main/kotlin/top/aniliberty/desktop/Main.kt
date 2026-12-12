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
        Window(
            onCloseRequest = ::exitApplication,
            title = "AniLiberty",
            state = rememberWindowState(width = 1360.dp, height = 800.dp, position = WindowPosition(Alignment.Center)),
        ) {
            AppTheme { App(repo) }
        }
    }
}
