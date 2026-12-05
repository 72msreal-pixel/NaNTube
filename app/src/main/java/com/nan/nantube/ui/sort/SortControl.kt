package com.nan.nantube.ui.sort

import com.nan.nantube.ui.DismissOnPopup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import com.nan.nantube.ui.IconClose
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.playlist.PlaylistSheetHandle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SortControl(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit, icon: ImageVector? = null) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.padding(horizontal = if (icon == null) 16.dp else 4.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(8.dp)).background(if (icon == null) NanColors.Surface else Color.Transparent)
            .clickable(role = Role.Button) { open = true }.heightIn(min = 32.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon?.let { Icon(it, null, Modifier.padding(end = 4.dp).size(20.dp)) }
        Text(label, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
        Icon(Lucide.ChevronDown, null, Modifier.size(16.dp))
    }
    if (!open) return

    DismissOnPopup { open = false }
    ModalBottomSheet(
        onDismissRequest = { open = false },
        modifier = Modifier.padding(horizontal = 8.dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(14.dp),
        containerColor = NanColors.Popup,
        contentColor = NanColors.Text,
        scrimColor = NanColors.OnSolid.copy(alpha = 0.6f),
        dragHandle = { PlaylistSheetHandle() }
    ) {
        Column(Modifier.fillMaxWidth()) {
            LazyColumn(Modifier.weight(1f, fill = false)) {
                itemsIndexed(options) { index, option ->
                    SortRow(
                        option,
                        Modifier.selectable(selected == index, role = Role.RadioButton) { onSelect(index); open = false },
                        icon = Lucide.Check.takeIf { selected == index }
                    )
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp), color = NanColors.Divider)
            SortRow(tr(TextKey.Cancel), Modifier.clickable(role = Role.Button) { open = false }, icon = IconClose)
        }
    }
}

@Composable
private fun SortRow(label: String, modifier: Modifier, icon: ImageVector?) {
    Row(
        Modifier.fillMaxWidth().then(modifier).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(36.dp)) { if (icon != null) Icon(icon, null, Modifier.size(24.dp)) }
        Text(label, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
    }
}
