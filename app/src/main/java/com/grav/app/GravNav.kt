package com.grav.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.grav.app.liquid.LiquidBottomTab
import com.grav.app.liquid.LiquidBottomTabs
import com.kyant.backdrop.Backdrop

enum class GravTab(val label: Int, @param:DrawableRes val icon: Int) {
    Home(R.string.nav_home, R.drawable.ic_grav_home),
    Scale(R.string.nav_scale, R.drawable.ic_grav_scale),
    History(R.string.nav_history, R.drawable.ic_grav_history),
    Daily(R.string.nav_daily, R.drawable.ic_grav_daily),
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
                    Icon(painterResource(tab.icon), contentDescription = stringResource(tab.label),
                        tint = if (selected) c.ink else c.ink.copy(alpha = 0.55f), modifier = Modifier.size(25.dp))
                }
            }
        }
    }
}
