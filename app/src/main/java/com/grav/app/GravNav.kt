package com.grav.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grav.app.liquid.LiquidBottomTab
import com.grav.app.liquid.LiquidBottomTabs
import com.kyant.backdrop.Backdrop

enum class GravTab(val label: Int, val selectedIcon: ImageVector, val icon: ImageVector) {
    Home(R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    Scale(R.string.nav_scale, Icons.Rounded.MonitorWeight, Icons.Outlined.MonitorWeight),
    Progress(R.string.nav_progress, Icons.Rounded.Insights, Icons.Outlined.Insights),
    History(R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History),
    Settings(R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune),
}

/**
 * Floating Liquid Glass tab bar, the same component as Mintline: Kyant's LiquidBottomTabs with a lens +
 * vibrancy bar and a glass droplet you can tap or drag between tabs. Icons only; each keeps a spoken label.
 */
@Composable
fun GravNavBar(current: GravTab, onSelect: (GravTab) -> Unit, backdrop: Backdrop, modifier: Modifier = Modifier) {
    val tabs = GravTab.entries
    val c = LocalGrav.current
    // One stable lambda reading State: the tabs remember their index keyed on it (see Mintline note).
    val selectedIndex = rememberUpdatedState(tabs.indexOf(current))
    val selectedProvider = remember { { selectedIndex.value } }
    Box(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        LiquidBottomTabs(
            selectedTabIndex = selectedProvider,
            onTabSelected = { onSelect(tabs[it]) },
            backdrop = backdrop,
            tabsCount = tabs.size,
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            tabs.forEach { tab ->
                val selected = tab == current
                LiquidBottomTab(onClick = { onSelect(tab) }) {
                    Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = stringResource(tab.label),
                        tint = c.ink, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}
