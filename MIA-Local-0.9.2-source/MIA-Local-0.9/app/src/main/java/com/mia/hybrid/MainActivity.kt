package com.mia.hybrid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mia.hybrid.diagnostics.CrashReporter
import com.mia.hybrid.ui.MiaRoot
import com.mia.hybrid.ui.MiaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReporter.install(applicationContext)
        val previousCrash = CrashReporter.readLastCrash(applicationContext)
        setContent {
            MiaTheme {
                var showCrashReport by remember { mutableStateOf(!previousCrash.isNullOrBlank()) }
                MiaRoot(context = this)
                if (showCrashReport && !previousCrash.isNullOrBlank()) {
                    AlertDialog(
                        onDismissRequest = { },
                        title = { Text("A MIA fechou na execução anterior", color = Color.White, fontWeight = FontWeight.Bold) },
                        text = {
                            Column {
                                Text(
                                    "Guarde este registro para identificar a causa. Ele fica salvo apenas no armazenamento privado do aplicativo.",
                                    color = Color.LightGray,
                                    fontSize = 12.sp
                                )
                                Text(
                                    previousCrash.take(3_500),
                                    color = Color(0xFF9FD8FF),
                                    fontSize = 10.sp,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                CrashReporter.clearLastCrash(applicationContext)
                                showCrashReport = false
                            }) { Text("Entendi") }
                        }
                    )
                }
            }
        }
    }
}
