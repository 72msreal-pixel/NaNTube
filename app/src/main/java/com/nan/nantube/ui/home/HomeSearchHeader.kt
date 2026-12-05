package com.nan.nantube.ui.home

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Compass
import com.composables.icons.lucide.Lucide
import com.nan.nantube.R
import com.nan.nantube.ui.IconMic
import com.nan.nantube.ui.NanColors

@Composable
fun HomeSearchHeader(onSearch: () -> Unit, onVoice: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.nantube_logo), "NaNTube", Modifier.size(112.dp))
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            HeaderButton(Lucide.Compass, tr(TextKey.Discover))
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(NanColors.Surface)
                    .clickable(onClick = onSearch)
                    .padding(start = 18.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(tr(TextKey.SearchOnNantube), fontSize = 16.sp, color = NanColors.TextSecondary)
            }
            HeaderButton(IconMic, tr(TextKey.SearchByVoice), onVoice)
        }
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, description: String, onClick: (() -> Unit)? = null) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(NanColors.Surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, description, Modifier.size(22.dp))
    }
}
