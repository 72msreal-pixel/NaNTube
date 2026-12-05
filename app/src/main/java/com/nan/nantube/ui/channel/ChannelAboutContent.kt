package com.nan.nantube.ui.channel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TrendingUp
import com.nan.nantube.data.ChannelAbout
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.openLink
import com.nan.nantube.ui.plainClickable

@Composable
internal fun ChannelAboutContent(about: ChannelAbout) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 72.dp)) {
        about.description?.let {
            Heading(tr(TextKey.ChannelDescription))
            SelectionContainer { Text(it, fontSize = 14.sp, lineHeight = 18.sp) }
        }
        if (about.links.isNotEmpty()) {
            Heading(tr(TextKey.ChannelLinks))
            about.links.forEach { link ->
                Row(Modifier.padding(vertical = 8.dp).plainClickable { openLink(context, link.url) }, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        AsyncImage(model = link.icon, contentDescription = null, modifier = Modifier.size(18.dp).clip(RoundedCornerShape(4.dp)))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(link.title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text(link.text, fontSize = 14.sp, color = NanColors.Blue)
                    }
                }
            }
        }
        Heading(tr(TextKey.ChannelMoreInfo))
        about.url?.let { url -> Fact(Lucide.Globe, url.substringAfter("://"), link = true) { openLink(context, url) } }
        about.country?.let { Fact(Lucide.Globe, it) }
        about.joined?.let { Fact(Lucide.Info, it) }
        about.views?.let { Fact(Lucide.TrendingUp, it) }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 20.dp, bottom = 12.dp))

@Composable
private fun Fact(icon: ImageVector, text: String, link: Boolean = false, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.padding(vertical = 8.dp).then(if (onClick != null) Modifier.plainClickable(onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, fontSize = 14.sp, color = if (link) NanColors.Blue else NanColors.Text)
    }
}
