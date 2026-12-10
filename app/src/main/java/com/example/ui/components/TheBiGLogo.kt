package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.DisplayFontFamily

/**
 * Official Unified TheBiG Logo:
 * Uses the minimalist geometric trophy & soccer pentagon emblem on dark navy (#0F172A).
 */
@Composable
fun TheBiGLogo(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    showText: Boolean = true
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val corner = (size * 0.24f)
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(corner))
                .background(Color(0xFF0F172A))
                .border(
                    width = (size * 0.035f).coerceAtLeast(1.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.45f),
                    shape = RoundedCornerShape(corner)
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.thebig_brand_logo),
                contentDescription = "Logo TheBiG",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showText) {
            Spacer(modifier = Modifier.width(10.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = "The",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = (size.value * 0.50f).sp,
                    color = Color.White
                )
                Text(
                    text = "BiG",
                    fontFamily = DisplayFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = (size.value * 0.60f).sp,
                    color = Color(0xFFF59E0B)
                )
            }
        }
    }
}

@Composable
fun TheBiGLogoVector(size: Dp = 40.dp) {
    TheBiGLogo(size = size, showText = false)
}
