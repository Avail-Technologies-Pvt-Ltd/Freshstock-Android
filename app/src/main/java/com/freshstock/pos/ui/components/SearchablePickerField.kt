package com.freshstock.pos.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.freshstock.pos.ui.theme.ContinuousRoundedCornerShape
import com.freshstock.pos.ui.theme.FreshStockColors

@Composable
fun <T> SearchablePickerField(
    label: String,
    placeholder: String,
    items: List<T>,
    selectedItem: T?,
    itemKey: (T) -> String,
    itemTitle: (T) -> String,
    itemSubtitle: (T) -> String,
    matchesQuery: (T, String) -> Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    initialQuery: String = selectedItem?.let(itemTitle) ?: "",
    allowCustomText: Boolean = false,
    isExactMatch: (T, String) -> Boolean = { item, q -> itemTitle(item).equals(q, ignoreCase = true) },
    onQueryChange: ((String) -> Unit)? = null
) {
    var query by remember { mutableStateOf(initialQuery) }
    var expanded by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(selectedItem) {
        if (selectedItem != null && query.isBlank()) {
            query = itemTitle(selectedItem)
        }
    }

    val filtered = remember(items, query, expanded, selectedItem) {
        val currentTitle = selectedItem?.let(itemTitle)
        if (query.isBlank() || (currentTitle != null && query == currentTitle && expanded)) {
            items
        } else {
            items.filter { matchesQuery(it, query.trim()) }
        }
    }

    val trimmedQuery = query.trim()
    val showCreateNewOption = allowCustomText &&
        trimmedQuery.isNotBlank() &&
        selectedItem == null &&
        items.none { isExactMatch(it, trimmedQuery) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { next ->
                query = next
                expanded = true
                onQueryChange?.invoke(next)
            },
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showCreateNewOption) {
                        Surface(
                            color = FreshStockColors.WarningAmber.copy(alpha = 0.16f),
                            shape = ContinuousRoundedCornerShape(999.dp)
                        ) {
                            Text(
                                "New",
                                color = FreshStockColors.WarningAmber,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = {
                            query = ""
                            expanded = true
                            onQueryChange?.invoke("")
                            focusRequester.requestFocus()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }
                    IconButton(onClick = { expanded = !expanded }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Toggle list", modifier = Modifier.size(20.dp))
                    }
                }
            },
            supportingText = if (showCreateNewOption) {
                {
                    Text(
                        "Will create \"$trimmedQuery\" on save",
                        color = FreshStockColors.WarningAmber,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            } else null,
            singleLine = true,
            shape = ContinuousRoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
        )

        if (expanded) {
            val listScroll = rememberScrollState()
            Surface(
                color = Color.White,
                shape = ContinuousRoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, FreshStockColors.NavyMid.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 185.dp)
            ) {
                if (filtered.isEmpty() && !showCreateNewOption) {
                    Text(
                        "No matches for \"$query\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = FreshStockColors.TextSecondary,
                        modifier = Modifier.padding(12.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawVerticalScrollbar(listScroll)
                            .verticalScroll(listScroll)
                            .padding(end = 6.dp)
                    ) {
                        if (showCreateNewOption) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(FreshStockColors.GreenSoft.copy(alpha = 0.7f))
                                    .clickable {
                                        query = trimmedQuery
                                        onQueryChange?.invoke(trimmedQuery)
                                        expanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = FreshStockColors.GreenPrimary, modifier = Modifier.size(16.dp))
                                Text(
                                    "Use new \"$trimmedQuery\" (creates on save)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FreshStockColors.GreenOnSoft
                                )
                            }
                            if (filtered.isNotEmpty()) {
                                HorizontalDivider(color = FreshStockColors.BorderLight)
                            }
                        }
                        filtered.forEachIndexed { idx, entry ->
                            val isSelected = selectedItem != null && itemKey(entry) == itemKey(selectedItem)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSelected) FreshStockColors.GreenSoft else Color.Transparent)
                                    .clickable {
                                        onSelect(entry)
                                        query = itemTitle(entry)
                                        expanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        itemTitle(entry),
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = FreshStockColors.NavyDark,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    val sub = itemSubtitle(entry)
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.labelSmall, color = FreshStockColors.TextSecondary)
                                    }
                                }
                                if (isSelected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = FreshStockColors.GreenPrimary, modifier = Modifier.size(16.dp))
                                }
                            }
                            if (idx < filtered.lastIndex) {
                                HorizontalDivider(color = FreshStockColors.BorderLight.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}
