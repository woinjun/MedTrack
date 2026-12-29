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
    private val protection by lazy {com.medtrack.data.Protection(this)}
    private var locked=androidx.compose.runtime.mutableStateOf(true)
    private var stoppedAt:Long?=null
    override fun onStop() {
        stoppedAt=android.os.SystemClock.elapsedRealtime()
        super.onStop()
    }
    override fun onStart() {
        val elapsed=stoppedAt?.let {android.os.SystemClock.elapsedRealtime()-it}
        if(protection.enabled && elapsed!=null && elapsed>=protection.delay*1000L) locked.value=true
        super.onStart()
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        locked.value=protection.enabled
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val board by viewModel.dashboard.board.collectAsStateWithLifecycle(com.medtrack.data.Board())
            MedTrackTheme(state.preferences.theme,board.look.color,board.look.font) {
                if(locked.value) com.medtrack.feature.main.Unlock(protection) {locked.value=false}
                else MedTrackApp(state, viewModel::updatePreferences, viewModel.contacts, viewModel.sales, viewModel.finance,board,viewModel.dashboard,viewModel.exchange,BuildConfig.REPOSITORY)
            }
        }
    }
}
