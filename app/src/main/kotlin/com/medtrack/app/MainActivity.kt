package com.medtrack.app

import android.os.Bundle
import androidx.core.graphics.drawable.toDrawable
import androidx.core.content.edit
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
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
        val protection=com.medtrack.data.Protection(this)
        protection.retireLegacyOptions()
        val version=BuildConfig.VERSION_NAME.substringBefore("-")
        val changed=protection.prefs.getString("installed",null)!=version
        val upgrading=changed && getDatabasePath("medtrack.db").exists()
        if(changed && !upgrading)protection.prefs.edit {putString("installed",version)}
        enableEdgeToEdge()
        setContent {
            var preparing by remember {mutableStateOf(upgrading)}
            if(preparing){
                androidx.compose.material3.Text("正在创建升级恢复点…")
                LaunchedEffect(Unit){
                    try {
                        protection.checkpoint(viewModel.exchange.db,version)
                        protection.prefs.edit {putString("installed",version)}
                    }catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(_:Exception){android.widget.Toast.makeText(this@MainActivity,"升级恢复点未创建，请在数据管理中手动备份",android.widget.Toast.LENGTH_LONG).show()}
                    finally {preparing=false}
                }
                return@setContent
            }
            val state by viewModel.state.collectAsStateWithLifecycle()
            MedTrackTheme(state.preferences.theme) {
                val background=androidx.compose.material3.MaterialTheme.colorScheme.background
                val light=background.luminance()>.45f
                val previous=remember {intArrayOf(0)}
                SideEffect {
                    val color=background.toArgb()
                    if(previous[0]==color)return@SideEffect
                    previous[0]=color
                    window.setBackgroundDrawable(color.toDrawable())
                    androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply {
                        isAppearanceLightStatusBars=light
                        isAppearanceLightNavigationBars=light
                    }
                }
                MedTrackApp(state, viewModel::updatePreferences, viewModel.contacts, viewModel.sales, viewModel.exchange,BuildConfig.REPOSITORY)
            }
        }
    }
}
