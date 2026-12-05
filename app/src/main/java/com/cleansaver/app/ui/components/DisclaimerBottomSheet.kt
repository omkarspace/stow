package com.cleansaver.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cleansaver.app.R
import com.cleansaver.app.core.util.StowHaptics
import com.cleansaver.app.ui.theme.StowCeramic
import com.cleansaver.app.ui.theme.StowCharcoal
import com.cleansaver.app.ui.theme.StowGraphite
import com.cleansaver.app.ui.theme.StowGunmetal
import com.cleansaver.app.ui.theme.StowInkMutedOnDark
import com.cleansaver.app.ui.theme.StowInkOnDark
import com.cleansaver.app.ui.theme.StowOnVermilion
import com.cleansaver.app.ui.theme.StowVermilion

/**
 * Crisp 1-screen Tactile Hardware Welcome Onboarding replacing the legacy legal disclaimer dialog.
 */
@Composable
fun DisclaimerBottomSheet(
    onAccept: () -> Unit
) {
    val view = LocalView.current
    Dialog(
        onDismissRequest = { /* Require explicit start */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = StowCharcoal,
            border = BorderStroke(1.dp, StowGunmetal)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StowCeramic,
                            border = BorderStroke(1.dp, StowGunmetal.copy(alpha = 0.22f)),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = "Stow",
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "STOW®",
                            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = StowInkOnDark
                        )
                    }
                    StowLavenderBadge(text = "ON-DEVICE")
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "Your pocket\nmedia vault.",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 38.sp
                    ),
                    color = StowInkOnDark
                )

                Spacer(modifier = Modifier.height(16.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WelcomeSpecRow(
                        number = "01",
                        title = "1,000+ sites, carousels & audio",
                        subtitle = "YouTube 4K MKV, Instagram Carousels & Highlights, TikTok, X, Reddit & SoundCloud."
                    )
                    WelcomeSpecRow(
                        number = "02",
                        title = "100% local — zero ads or tracking",
                        subtitle = "Runs embedded yt-dlp Nightly & FFmpeg directly on your phone. No logins needed."
                    )
                    WelcomeSpecRow(
                        number = "03",
                        title = "Share from any app in 1 tap",
                        subtitle = "Tap Share anywhere and pick Stow. Please respect creator rights & local laws."
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = {
                        StowHaptics.snap(view)
                        onAccept()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StowVermilion,
                        contentColor = StowOnVermilion
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
                ) {
                    Text("GET STARTED →", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun WelcomeSpecRow(
    number: String,
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StowGraphite,
        border = BorderStroke(1.dp, StowGunmetal),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelLarge,
                color = StowVermilion,
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = StowInkOnDark
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = StowInkMutedOnDark
                )
            }
        }
    }
}
