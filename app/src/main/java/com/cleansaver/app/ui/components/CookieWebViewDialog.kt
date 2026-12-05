package com.cleansaver.app.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cleansaver.app.core.config.AppConfig
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowPineDark
import com.cleansaver.app.ui.theme.StowPineElevated
import com.cleansaver.app.util.NetscapeCookieFormatter

/**
 * Strictly opt-in on-device WebView cookie generator.
 * Lets users sign into YouTube, Instagram, X, TikTok, or Reddit with a burner account and
 * exports session cookies directly into local Netscape `cookies.txt` — never sent off-device.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CookieWebViewDialog(
    onCookiesCaptured: (netscapeCookies: String, siteLabel: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSite by remember { mutableStateOf(NetscapeCookieFormatter.SUPPORTED_SITES.first()) }
    var statusText by remember { mutableStateOf("Sign in below, then tap SAVE COOKIES.") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                loadUrl("about:blank")
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = StowPineDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = StowInkOnDark)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Cookie Generator",
                                style = MaterialTheme.typography.titleMedium,
                                color = StowInkOnDark
                            )
                            Text(
                                text = "100% local · use a burner account",
                                style = MaterialTheme.typography.labelSmall,
                                color = StowInkMutedOnDark
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val cm = CookieManager.getInstance()
                            cm.flush()
                            val pairs = buildList {
                                selectedSite.cookieDomains.forEach { domain ->
                                    val raw = cm.getCookie(domain).orEmpty()
                                    if (raw.isNotBlank()) add(domain to raw)
                                }
                                webViewRef?.url?.let { currentUrl ->
                                    val raw = cm.getCookie(currentUrl).orEmpty()
                                    if (raw.isNotBlank()) add(currentUrl to raw)
                                }
                            }
                            val formatted = NetscapeCookieFormatter.formatToNetscape(pairs)
                            if (formatted.isBlank()) {
                                statusText = "No cookies found yet — complete sign-in first."
                            } else {
                                onCookiesCaptured(formatted, selectedSite.label)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StowLavender,
                            contentColor = StowOnVermilion
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("SAVE COOKIES", style = MaterialTheme.typography.labelSmall)
                    }
                }

                // Site selector strip
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(NetscapeCookieFormatter.SUPPORTED_SITES, key = { it.id }) { site ->
                        val active = site.id == selectedSite.id
                        FilterChip(
                            selected = active,
                            onClick = {
                                selectedSite = site
                                statusText = "Loading ${site.label}..."
                                webViewRef?.loadUrl(site.loginUrl)
                            },
                            label = { Text(site.label, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = if (active) {
                                { Icon(Icons.Default.Cookie, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StowLavender,
                                selectedLabelColor = StowOnVermilion,
                                selectedLeadingIconColor = StowOnVermilion,
                                containerColor = StowPineElevated,
                                labelColor = StowInkOnDark
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = StowLavender,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                // Sandboxed WebView
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = AppConfig.MOBILE_BROWSER_USER_AGENT
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean = false

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    statusText = "Signed in? Tap SAVE COOKIES (${selectedSite.label})"
                                }
                            }
                            loadUrl(selectedSite.loginUrl)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                )
            }
        }
    }
}
