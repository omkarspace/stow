package com.cleansaver.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowLavender
import com.cleansaver.app.ui.theme.StowPineDark

@Composable
fun DisclaimerBottomSheet(
    onAccept: () -> Unit
) {
    Dialog(
        onDismissRequest = { /* Require explicit accept */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "STOW®",
                        style = MaterialTheme.typography.headlineMedium,
                        color = StowInkOnDark
                    )
                    StowLavenderBadge(text = "ON-DEVICE")
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Install & use. Zero logins, zero trackers.",
                    style = MaterialTheme.typography.titleLarge,
                    color = StowInkOnDark
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "• 100% on-device — powered by local yt-dlp + FFmpeg, with zero backend servers.\n" +
                        "• Zero ads, zero analytics, and zero account credentials required.\n" +
                        "• Tip: Share any link from YouTube, Instagram, TikTok, X, or Reddit directly to Stow for 1-tap saving.\n" +
                        "• Independent open-source utility; please respect creator rights and local laws.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark
                )

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StowLavender,
                        contentColor = StowPineDark
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("CONTINUE", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
