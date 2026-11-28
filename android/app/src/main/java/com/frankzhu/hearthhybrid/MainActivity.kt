package com.frankzhu.hearthhybrid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.frankzhu.hearthhybrid.ui.HearthRootScreen
import com.frankzhu.hearthhybrid.ui.HearthViewModel
import com.frankzhu.hearthhybrid.ui.HearthViewModelFactory
import com.frankzhu.hearthhybrid.ui.theme.EmberTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val hearthApp = application as HearthApp
        setContent {
            EmberTheme {
                val vm: HearthViewModel = viewModel(
                    factory = HearthViewModelFactory(hearthApp)
                )
                HearthRootScreen(viewModel = vm)
            }
        }
    }
}
