package dev.phi8.dynamicisland

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFB7A4FF), background = Color(0xFF09090D),
                surface = Color(0xFF17171F), onSurface = Color.White
            )) {
                var refresh by remember { mutableIntStateOf(0) }
                val overlay = Settings.canDrawOverlays(this)
                val notifications = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
                Column(
                    Modifier.fillMaxSize().background(Color(0xFF09090D)).verticalScroll(rememberScrollState()).padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Dynamic Island", fontSize = 30.sp, color = Color.White)
                    Text("A lightweight Android live-activity pill. Enable only the access you want to use.", color = Color.LightGray)
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.width(190.dp).height(48.dp).background(Color.Black, RoundedCornerShape(30.dp)), contentAlignment = Alignment.Center) {
                            Text("●  Ready for your day", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    PermissionCard("Display over other apps", "Required to show the pill above other apps.", overlay, "Grant overlay access") {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    }
                    PermissionCard("Notification access", "Optional. Reads notification titles locally to show brief previews. Notification content is not uploaded.", notifications, "Configure notification access") {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                    PermissionCard("Notifications", "Allows the app to show its persistent service status on Android 13+.", android.os.Build.VERSION.SDK_INT < 33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED, "Allow notifications") {
                        if (android.os.Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 10)
                    }
                    Button(
                        onClick = {
                            if (Settings.canDrawOverlays(this@MainActivity)) {
                                startForegroundService(Intent(this@MainActivity, IslandService::class.java))
                            } else {
                                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = overlay
                    ) { Text("Enable Dynamic Island") }
                    OutlinedButton(onClick = { stopService(Intent(this@MainActivity, IslandService::class.java)); refresh++ }, modifier = Modifier.fillMaxWidth()) { Text("Turn off overlay") }
                    Text("How permissions work", color = Color(0xFFB7A4FF), fontSize = 18.sp)
                    Text("• Overlay access displays the pill.\n• Notification access is optional and is used only for on-device previews.\n• Music metadata can be shown when Android exposes an active media session.\n• Some manufacturers restrict background overlays; battery optimisation may affect reliability.", color = Color.LightGray)
                    Text("Permission status refreshes when you reopen this screen.", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(title: String, detail: String, granted: Boolean, action: String, onClick: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF17171F)), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f), color = Color.White)
                Text(if (granted) "Enabled" else "Not enabled", color = if (granted) Color(0xFF8BE0AE) else Color(0xFFFFC078), fontSize = 12.sp)
            }
            Text(detail, color = Color.LightGray, fontSize = 13.sp)
            if (!granted) OutlinedButton(onClick = onClick) { Text(action) }
        }
    }
}
