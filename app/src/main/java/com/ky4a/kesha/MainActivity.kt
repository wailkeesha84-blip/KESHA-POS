package com.ky4a.kesha

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = KeshaDatabaseHelper(this)
        val license = LicenseManager(this, db)
        setContent {
            MaterialTheme {
                MainPosScreen(db = db, license = license)
            }
        }
    }
}
