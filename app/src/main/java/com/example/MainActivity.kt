package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.ui.MinesweeperScreen
import com.example.game.ui.ProvideAppLanguage
import com.example.game.viewmodel.MinesweeperViewModel
import com.example.ui.theme.AppPalettes
import com.example.ui.theme.MinesweeperTheme

class MainActivity : ComponentActivity() {
  private val viewModel: MinesweeperViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val lifecycleOwner = LocalLifecycleOwner.current
      val isLightTheme = AppPalettes.forTexture(uiState.settings.textureId).isLight

      LaunchedEffect(isLightTheme) {
        val barStyle = if (isLightTheme) {
          SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        } else {
          SystemBarStyle.dark(Color.TRANSPARENT)
        }
        enableEdgeToEdge(
          statusBarStyle = barStyle,
          navigationBarStyle = barStyle,
        )
      }

      DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.setAppPaused(true)
            Lifecycle.Event.ON_RESUME -> viewModel.setAppPaused(false)
            else -> Unit
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      ProvideAppLanguage(languageCode = uiState.settings.languageCode) {
        MinesweeperTheme(textureId = uiState.settings.textureId) {
          MinesweeperScreen(
            uiState = uiState,
            viewModel = viewModel,
          )
        }
      }
    }
  }
}
