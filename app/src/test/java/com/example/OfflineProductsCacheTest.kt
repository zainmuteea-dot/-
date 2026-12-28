package com.example

import com.example.data.local.OfflineProductsCache
import com.example.data.local.ProductEntity
import com.example.data.model.ShopCategory
import com.example.data.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class OfflineProductsCacheTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleProduct(
        id: Long = 1L,
        name: String = "دفتر مدرسي 100 ورقة",
        wholesale: Double = 250.0,
        retail: Double = 450.0,
        stock: Int = 18,
        imageBase64: String? = null
    ) = ProductEntity(
        id = id,
        name = name,
        category = "STATIONERY",
        wholesalePrice = wholesale,
        retailPrice = retail,
        stockQuantity = stock,
        barcode = "629100001234",
        imageUrl = "https://example.com/item.jpg",
        imageBase64 = imageBase64,
        packSize = 12,
        packPrice = 5000.0,
        addedBy = "uid-mgr",
        addedByName = "المدير",
        unit = "دفتر",
        description = "ورق أبيض فاخر",
        isAvailableForSale = true,
        wholesaleSalePrice = 400.0,
        purchasePackSize = 12,
        purchasePackPrice = 2800.0,
        purchaseUnitLabel = "درزن",
        categoryId = "cat_stationery"
    )

    @Test
    fun `cashier cache preserves sellable product fields and wholesalePrice offline`() {
        val cache = OfflineProductsCache(tempFolder.root)
        val largeValidBase64 = "A".repeat(80_000)

        cache.saveProducts(
            shopId = "shop-1",
            role = UserRole.CASHIER,
            products = listOf(sampleProduct(imageBase64 = largeValidBase64))
        )

        val loaded = cache.loadProducts("shop-1", UserRole.CASHIER)
        assertEquals(1, loaded.size)
        val item = loaded.first()
        assertEquals("دفتر مدرسي 100 ورقة", item.name)
        assertEquals(250.0, item.wholesalePrice, 0.0)
        assertEquals(450.0, item.retailPrice, 0.0)
        assertEquals(200.0, item.unitProfit, 0.0)
        assertEquals(18, item.stockQuantity)
        assertEquals("629100001234", item.barcode)
        assertEquals(largeValidBase64, item.imageBase64)
        assertTrue(item.isAvailableForSale)
    }

    @Test
    fun `manager and cashier caches and different shops are strictly isolated`() {
        val cache = OfflineProductsCache(tempFolder.root)
        cache.saveProducts("shop-A", UserRole.MANAGER, listOf(sampleProduct(id = 1L, wholesale = 300.0)))
        cache.saveProducts("shop-A", UserRole.CASHIER, listOf(sampleProduct(id = 2L, name = "قلم", wholesale = 300.0)))
        cache.saveProducts("shop-B", UserRole.CASHIER, listOf(sampleProduct(id = 3L, name = "لعبة", wholesale = 900.0)))

        val mgrA = cache.loadProducts("shop-A", UserRole.MANAGER)
        val cashA = cache.loadProducts("shop-A", UserRole.CASHIER)
        val cashB = cache.loadProducts("shop-B", UserRole.CASHIER)

        assertEquals(1, mgrA.size)
        assertEquals(300.0, mgrA.first().wholesalePrice, 0.0)

        assertEquals(1, cashA.size)
        assertEquals("قلم", cashA.first().name)
        assertEquals(300.0, cashA.first().wholesalePrice, 0.0)

        assertEquals(1, cashB.size)
        assertEquals("لعبة", cashB.first().name)
        assertEquals(900.0, cashB.first().wholesalePrice, 0.0)

        cache.clearShop("shop-A")
        assertTrue(cache.loadProducts("shop-A", UserRole.MANAGER).isEmpty())
        assertTrue(cache.loadProducts("shop-A", UserRole.CASHIER).isEmpty())
        assertEquals(1, cache.loadProducts("shop-B", UserRole.CASHIER).size)
    }

    @Test
    fun `categories round trip cleanly and corrupt cache fails safe`() {
        val cache = OfflineProductsCache(tempFolder.root)
        val cats = listOf(
            ShopCategory(id = "c1", name = "أدوات مكتبية", createdBy = "u1", createdAtMillis = 123L),
            ShopCategory(id = "c2", name = "إلكترونيات", createdBy = "u1", createdAtMillis = 456L)
        )
        cache.saveCategories("shop-1", cats)
        assertEquals(cats, cache.loadCategories("shop-1"))

        val corrupt = File(tempFolder.root, "offline_cache/products_shop-1_cashier.bin")
        corrupt.parentFile?.mkdirs()
        corrupt.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(cache.loadProducts("shop-1", UserRole.CASHIER).isEmpty())
    }

    @Test
    fun `path traversal shopId is safely confined inside offline_cache directory`() {
        val cache = OfflineProductsCache(tempFolder.root)
        cache.saveProducts("../escape/shop", UserRole.CASHIER, listOf(sampleProduct()))
        val loaded = cache.loadProducts("../escape/shop", UserRole.CASHIER)
        assertEquals(1, loaded.size)
        assertTrue(File(tempFolder.root, "escape").exists().not())
    }
}
