package com.example

import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.data.model.SaleNotificationsMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SaleNotificationsTest {

    @Test
    fun buildsNewestFirst_enrichesProductInfo_skipsReturns_andShowsAllCashiers() {
        val pen = ProductEntity(
            id = 1L,
            name = "قلم أزرق",
            category = "أدوات مكتبية",
            wholesalePrice = 80.0,
            retailPrice = 100.0,
            stockQuantity = 10,
            imageUrl = "https://example.com/pen.jpg"
        )
        val sales = listOf(
            SaleEntity(id = 10, productId = 1, productName = "قلم أزرق", quantitySold = 2, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = 200.0, totalProfit = 40.0, cashierName = "الكاشير (أحمد)", soldAt = 1000L),
            SaleEntity(id = 11, productId = 1, productName = "قلم أزرق", quantitySold = -1, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = -100.0, totalProfit = -20.0, cashierName = "الكاشير (أحمد)", soldAt = 2000L),
            SaleEntity(id = 12, productId = 1, productName = "قلم أزرق", quantitySold = 3, unitWholesalePrice = 80.0, unitRetailPrice = 100.0, totalAmount = 300.0, totalProfit = 60.0, cashierName = "الكاشير (محمد)", soldAt = 3000L)
        )

        val notifications = SaleNotificationsMapper.buildNotifications(
            sales = sales,
            products = listOf(pen),
            clearedKeys = emptySet()
        )

        // Return entry excluded; newest first: محمد (3000L) then أحمد (1000L)
        assertEquals(listOf("محمد", "أحمد"), notifications.map { it.cashierName })
        assertEquals(listOf(3, 2), notifications.map { it.quantitySold })
        assertEquals("https://example.com/pen.jpg", notifications.first().imageSource)
        assertEquals(100.0, notifications.first().unitRetailPrice, 0.01)
        assertEquals(300.0, notifications.first().totalAmount, 0.01)
        assertEquals(60.0, notifications.first().totalProfit, 0.01)
    }

    @Test
    fun tracksUnreadCount_marksRead_andAllowsClearingWhileKeepingFutureSales() {
        val sale1 = SaleEntity(id = 1, productId = 1, productName = "دفتر", quantitySold = 1, unitWholesalePrice = 40.0, unitRetailPrice = 60.0, totalAmount = 60.0, totalProfit = 20.0, cashierName = "الكاشير (أحمد)", soldAt = 1000L)
        val sale2 = SaleEntity(id = 2, productId = 1, productName = "دفتر", quantitySold = 2, unitWholesalePrice = 40.0, unitRetailPrice = 60.0, totalAmount = 120.0, totalProfit = 40.0, cashierName = "الكاشير (محمد)", soldAt = 2000L)
        val sale3 = SaleEntity(id = 3, productId = 1, productName = "دفتر", quantitySold = 1, unitWholesalePrice = 40.0, unitRetailPrice = 60.0, totalAmount = 60.0, totalProfit = 20.0, cashierName = "المدير (زين)", soldAt = 3000L)

        // Initial snapshot: sale1 & sale2 already exist -> unread starts at 0 after initial seed
        val initialList = SaleNotificationsMapper.buildNotifications(listOf(sale1, sale2), emptyList(), emptySet())
        val initialReadKeys = initialList.map { it.key }.toSet()
        assertEquals(0, SaleNotificationsMapper.countUnread(initialList, initialReadKeys))

        // Real-time push arrives from another device (sale3)
        val withNewSale = SaleNotificationsMapper.buildNotifications(listOf(sale1, sale2, sale3), emptyList(), emptySet())
        assertEquals(1, SaleNotificationsMapper.countUnread(withNewSale, initialReadKeys))

        // Opening bell marks all current items read
        val afterOpenReadKeys = initialReadKeys + withNewSale.map { it.key }
        assertEquals(0, SaleNotificationsMapper.countUnread(withNewSale, afterOpenReadKeys))

        // Clear all clears current 3 notifications
        val clearedKeys = withNewSale.map { it.key }.toSet()
        assertTrue(SaleNotificationsMapper.buildNotifications(listOf(sale1, sale2, sale3), emptyList(), clearedKeys).isEmpty())

        // A subsequent sale arrives later -> immediately visible & unreadCount == 1
        val sale4 = SaleEntity(id = 4, productId = 1, productName = "قلم", quantitySold = 1, unitWholesalePrice = 10.0, unitRetailPrice = 20.0, totalAmount = 20.0, totalProfit = 10.0, cashierName = "الكاشير (سالم)", soldAt = 4000L)
        val afterClearWithNew = SaleNotificationsMapper.buildNotifications(listOf(sale1, sale2, sale3, sale4), emptyList(), clearedKeys)
        assertEquals(1, afterClearWithNew.size)
        assertEquals("سالم", afterClearWithNew.single().cashierName)
        assertEquals(1, SaleNotificationsMapper.countUnread(afterClearWithNew, afterOpenReadKeys))
    }
}
