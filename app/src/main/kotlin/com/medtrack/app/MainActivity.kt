package com.medtrack.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.medtrack.designsystem.MedTrackTheme
import com.medtrack.feature.main.MainViewModel
import com.medtrack.feature.main.MedTrackApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        com.medtrack.data.Protection(this).retireLegacyOptions()
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val board by viewModel.dashboard.board.collectAsStateWithLifecycle(com.medtrack.data.Board())
            MedTrackTheme(state.preferences.theme,board.look.color,board.look.font) {
                MedTrackApp(state, viewModel::updatePreferences, viewModel.contacts, viewModel.sales, viewModel.finance,board,viewModel.dashboard,viewModel.exchange,BuildConfig.REPOSITORY)
            }
        }
    }
}
