package com.myuiu.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.myuiu.AppGraph
import com.myuiu.platform.BrowserEngine
import com.myuiu.platform.DesktopPlatform
import com.myuiu.ui.App
import javax.imageio.ImageIO

fun main() = application {
    val platform = remember { DesktopPlatform() }
    val graph = remember { AppGraph(platform) }
    val icon = remember {
        Thread.currentThread().contextClassLoader.getResourceAsStream("icon.png")
            ?.use { BitmapPainter(ImageIO.read(it).toComposeImageBitmap()) }
    }

    // Prepare the built-in browser in the background (downloaded once, on first launch).
    LaunchedEffect(Unit) { BrowserEngine.start(platform.dataDir, graph.scope) }

    Window(
        onCloseRequest = {
            graph.close()
            BrowserEngine.dispose()
            exitApplication()
        },
        title = "myUIU",
        icon = icon,
        state = rememberWindowState(size = DpSize(1180.dp, 800.dp)),
    ) {
        window.minimumSize = java.awt.Dimension(480, 560)
        val snackbar = remember { SnackbarHostState() }
        LaunchedEffect(Unit) {
            platform.messages.collect { snackbar.showSnackbar(it) }
        }
        Box(Modifier.fillMaxSize()) {
            App(graph)
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}
