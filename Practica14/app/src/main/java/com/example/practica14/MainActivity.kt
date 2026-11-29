package com.example.practica14

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val ctx = applicationContext
        org.osmdroid.config.Configuration.getInstance().load(
            ctx,
            ctx.getSharedPreferences("osmdroid", 0)
        )

        // Asignamos una firma única, eliminando cualquier rastro de "com.example"
        org.osmdroid.config.Configuration.getInstance().userAgentValue =
            "Practical14_Gibran_UAS/1.0"

        enableEdgeToEdge()
        setContent {
            MapaOSMScreen()
        }
    }
}
