package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppTab
import com.example.data.model.CloudSyncStatus
import com.example.data.model.UserRole
import com.example.ui.theme.AlertError
import com.example.ui.theme.BrandBlue
import com.example.ui.theme.BrandBlueTint
import com.example.ui.theme.BrandMutedText
import com.example.ui.theme.BrandNavy
import com.example.ui.theme.BrandOrange
import com.example.ui.theme.BrandOrangeTint
import com.example.ui.theme.BrandOutline
import com.example.ui.theme.BrandSurface

@Composable
fun StoreRoleTopBar(
    activeRole: UserRole,
    syncStatus: CloudSyncStatus,
    onOpenSettingsClick: () -> Unit,
    onLockDeviceClick: () -> Unit,
    onSignOutClick: () -> Unit,
    pendingHandoversCount: Int = 0,
    onOpenHandoversClick: () -> Unit = {},
    unreadNotificationsCount: Int = 0,
    onOpenNotificationsClick: () -> Unit = {},
    onOpenAiAssistantClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val syncColor = when (syncStatus) {
        CloudSyncStatus.SYNCED -> BrandBlue
        CloudSyncStatus.SYNCING -> BrandBlue
        CloudSyncStatus.OFFLINE -> BrandOrange
        CloudSyncStatus.ERROR -> AlertError
    }
    val syncIcon = when (syncStatus) {
        CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
        CloudSyncStatus.SYNCING -> Icons.Filled.CloudSync
        CloudSyncStatus.OFFLINE, CloudSyncStatus.ERROR -> Icons.Filled.CloudOff
    }

    Surface(
        color = BrandSurface,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = BrandNavy,
                        shape = RoundedCornerShape(99.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (activeRole == UserRole.MANAGER) {
                                    Icons.Filled.AdminPanelSettings
                                } else {
                                    Icons.Filled.Person
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = activeRole.arabicTitle,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        color = BrandBlueTint,
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag("top_bar_sync_status")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = syncIcon,
                                contentDescription = syncStatus.shortLabel,
                                tint = syncColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = syncStatus.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = BrandNavy,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (activeRole.canAccessSettings) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onOpenHandoversClick,
                            modifier = Modifier.testTag("open_manager_handovers_button")
                        ) {
                            if (pendingHandoversCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = BrandOrange,
                                            contentColor = Color.White
                                        ) {
                                            Text("$pendingHandoversCount")
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AccountBalance,
                                        contentDescription = "تسليمات النقدية ($pendingHandoversCount بانتظار التأكيد)",
                                        tint = BrandOrange,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.AccountBalance,
                                    contentDescription = "تسليمات النقدية",
                                    tint = BrandBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        NotificationBellIconButton(
                            unreadCount = unreadNotificationsCount,
                            onClick = onOpenNotificationsClick
                        )

                        Surface(
                            onClick = onOpenSettingsClick,
                            shape = RoundedCornerShape(12.dp),
                            color = BrandBlueTint,
                            border = BorderStroke(1.dp, BrandOutline),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_settings_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "الإعدادات",
                                    tint = BrandBlue,
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = "الإعدادات",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = BrandNavy,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onOpenAiAssistantClick,
                            modifier = Modifier.testTag("open_cashier_ai_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = "المساعد الذكي",
                                tint = BrandOrange,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        NotificationBellIconButton(
                            unreadCount = unreadNotificationsCount,
                            onClick = onOpenNotificationsClick
                        )
                        IconButton(
                            onClick = onLockDeviceClick,
                            modifier = Modifier.testTag("lock_device_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = "قفل الجهاز",
                                tint = BrandNavy,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = onSignOutClick,
                            modifier = Modifier.testTag("cashier_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "تسجيل الخروج",
                                tint = BrandOrange,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = BrandOutline.copy(alpha = 0.7f))
        }
    }
}

@Composable
fun StoreBottomBar(
    allowedTabs: List<AppTab>,
    selectedTab: AppTab,
    lowStockCount: Int,
    cartUnitsCount: Int,
    unpaidDebtsCount: Int,
    pendingHandoversCount: Int = 0,
    onSelectTab: (AppTab) -> Unit
) {
    Column {
        HorizontalDivider(color = BrandOutline.copy(alpha = 0.8f))
        NavigationBar(
            containerColor = BrandSurface,
            windowInsets = WindowInsets.navigationBars,
            tonalElevation = 0.dp
        ) {
            allowedTabs.forEach { tab ->
                val selected = selectedTab == tab
                val badgeCount = badgeForTab(
                    tab = tab,
                    lowStockCount = lowStockCount,
                    cartUnitsCount = cartUnitsCount,
                    unpaidDebtsCount = unpaidDebtsCount,
                    pendingHandoversCount = pendingHandoversCount
                )
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        TabIconWithBadge(
                            icon = tabIcon(tab, selected),
                            label = tab.title,
                            badgeCount = badgeCount
                        )
                    },
                    label = {
                        Text(
                            text = tab.title,
                            style = if (allowedTabs.size >= 5) {
                                MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            } else {
                                MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            softWrap = false
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BrandOrange,
                        selectedTextColor = BrandOrange,
                        indicatorColor = BrandOrangeTint,
                        unselectedIconColor = BrandMutedText,
                        unselectedTextColor = BrandMutedText
                    ),
                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
fun StoreNavigationRail(
    allowedTabs: List<AppTab>,
    selectedTab: AppTab,
    lowStockCount: Int,
    cartUnitsCount: Int,
    unpaidDebtsCount: Int,
    pendingHandoversCount: Int = 0,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationRail(
        containerColor = BrandSurface
    ) {
        allowedTabs.forEach { tab ->
            val selected = selectedTab == tab
            val badgeCount = badgeForTab(
                tab = tab,
                lowStockCount = lowStockCount,
                cartUnitsCount = cartUnitsCount,
                unpaidDebtsCount = unpaidDebtsCount,
                pendingHandoversCount = pendingHandoversCount
            )
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    TabIconWithBadge(
                        icon = tabIcon(tab, selected),
                        label = tab.title,
                        badgeCount = badgeCount
                    )
                },
                label = {
                    Text(
                        text = tab.title,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = BrandOrange,
                    selectedTextColor = BrandOrange,
                    indicatorColor = BrandOrangeTint,
                    unselectedIconColor = BrandMutedText,
                    unselectedTextColor = BrandMutedText
                )
            )
        }
    }
}

private fun badgeForTab(
    tab: AppTab,
    lowStockCount: Int,
    cartUnitsCount: Int,
    unpaidDebtsCount: Int,
    pendingHandoversCount: Int
): Int = when (tab) {
    AppTab.INVENTORY -> lowStockCount
    AppTab.SALES -> cartUnitsCount
    AppTab.DEBTS -> unpaidDebtsCount
    AppTab.CASHIER_HANDOVER -> pendingHandoversCount
    AppTab.PROFIT_TABLE,
    AppTab.AI_ASSISTANT,
    AppTab.CASHIER_ADD_PRODUCT,
    AppTab.CASHIER_STATEMENT -> 0
}

@Composable
private fun TabIconWithBadge(
    icon: ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = BrandOrange,
                    contentColor = Color.White
                ) {
                    Text("$badgeCount")
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.INVENTORY -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
    AppTab.SALES -> if (selected) Icons.Filled.PointOfSale else Icons.Outlined.PointOfSale
    AppTab.PROFIT_TABLE -> if (selected) Icons.Filled.TableChart else Icons.Outlined.TableChart
    AppTab.DEBTS -> if (selected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet
    AppTab.AI_ASSISTANT -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    AppTab.CASHIER_ADD_PRODUCT -> if (selected) Icons.Filled.AddBox else Icons.Outlined.AddBox
    AppTab.CASHIER_STATEMENT -> if (selected) Icons.AutoMirrored.Filled.ReceiptLong else Icons.AutoMirrored.Outlined.ReceiptLong
    AppTab.CASHIER_HANDOVER -> if (selected) Icons.Filled.AccountBalance else Icons.Outlined.AccountBalance
}

@Composable
private fun NotificationBellIconButton(
    unreadCount: Int,
    onClick: () -> Unit
) {
    val badgeText = if (unreadCount > 99) "99+" else "$unreadCount"
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag("top_bar_notifications_bell")
    ) {
        if (unreadCount > 0) {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = AlertError,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("top_bar_notifications_badge")
                    ) {
                        Text(
                            text = badgeText,
                            maxLines = 1
                        )
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Filled.Notifications,
                    contentDescription = "الإشعارات ($unreadCount غير مقروءة)",
                    tint = BrandNavy,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Outlined.Notifications,
                contentDescription = "الإشعارات",
                tint = BrandNavy,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

