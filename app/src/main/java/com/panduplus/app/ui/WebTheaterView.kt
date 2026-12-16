package com.panduplus.app.ui

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebTheaterView(
    isCarMoving: Boolean,
    passengerMode: Boolean
) {
    var selectedUrl by remember { mutableStateOf("https://youtube.com") }

    if (isCarMoving && !passengerMode) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Mod Audio Sahaja (Kereta Bergerak)",
                color = AccentTeal,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Aktifkan Mod Penumpang (PRO) di aplikasi telefon untuk tontonan",
                color = TextMuted,
                fontSize = 13.sp
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChannelPill("YouTube", selectedUrl.contains("youtube")) {
                    selectedUrl = "https://youtube.com"
                }
                ChannelPill("RTM Klik", selectedUrl.contains("rtmklik")) {
                    selectedUrl = "https://rtm.gov.my"
                }
                ChannelPill("Tonton", selectedUrl.contains("tonton")) {
                    selectedUrl = "https://tonton.com.my"
                }
            }

            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp)),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        loadUrl(selectedUrl)
                    }
                },
                update = { webView ->
                    if (webView.url != selectedUrl) {
                        webView.loadUrl(selectedUrl)
                    }
                }
            )
        }
    }
}

@Composable
private fun ChannelPill(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) AccentTeal else Color(0xFF222731))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (active) BgDark else TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
