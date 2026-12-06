package com.nan.nantube.ui.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nan.nantube.ui.IconPlaylist
import com.nan.nantube.ui.NanColors

internal val COUNT_DIGITS = Regex("\\d[\\d.,]*")

internal fun fullUrl(url: String?): String? = url?.let { if (it.startsWith("//")) "https:$it" else it }

@Composable
internal fun PlaylistThumbnail(url: String?, label: String, modifier: Modifier = Modifier, corner: Dp = 12.dp, icon: ImageVector? = IconPlaylist) {
    Column(modifier) {
        val strip = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
        Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.84f).height(5.dp).clip(strip).background(NanColors.adaptive(Color(0xFF3A3A3A), Color(0xFFE8E8E8))))
        Spacer(Modifier.height(1.dp))
        Box(Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.92f).height(5.dp).clip(strip).background(NanColors.adaptive(Color(0xFF4A4A4A), Color(0xFFCACACA))))
        Spacer(Modifier.height(1.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(corner))
                .background(NanColors.Divider)
        ) {
            fullUrl(url)?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                icon?.let {
                    Icon(it, null, Modifier.size(14.dp), tint = Color.White)
                    Spacer(Modifier.width(4.dp))
                }
                Text(label, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, color = Color.White)
            }
        }
    }
}
