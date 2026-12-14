package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.navigation.NoorRayApp
import com.example.ui.viewmodel.NoorRayViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: NoorRayViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NoorRayApp(viewModel = viewModel)
        }
    }
}
