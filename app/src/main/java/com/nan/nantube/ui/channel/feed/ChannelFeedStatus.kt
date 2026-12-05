package com.nan.nantube.ui.channel.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nan.nantube.ui.LoadingFooter
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.PagedFeed

internal fun LazyListScope.channelFeedStatus(paged: PagedFeed<*>) {
    if (paged.items.isEmpty()) item(key = "status") {
        Box(Modifier.fillParentMaxHeight().fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val error = paged.error
            if (error == null) LoadingFooter()
            else Text(error, color = NanColors.TextSecondary, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
        }
    } else if (paged.loadingMore) item(key = "footer") { LoadingFooter() }
}
