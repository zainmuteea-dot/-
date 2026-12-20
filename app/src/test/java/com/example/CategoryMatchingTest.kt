package com.example

import com.example.data.local.ProductEntity
import com.example.data.model.ProductCategory
import com.example.data.model.ShopCategory
import com.example.data.model.ShopCategoryMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryMatchingTest {

    @Test
    fun toysWithArabicSpellingVariants_neverFallIntoStationery() {
        val variants = listOf("TOYS", "toys", "ألعاب أطفال", "ألعاب الأطفال", "العاب اطفال", "العاب الأطفال", "ألعاب")
        variants.forEach { raw ->
            assertEquals("Variant '$raw' must map to TOYS", ProductCategory.TOYS, ProductCategory.fromStorageKeyOrNull(raw))
            assertEquals("Variant '$raw' categoryEnum must be TOYS", ProductCategory.TOYS, ProductCategory.fromStorageKey(raw))
        }
        assertNull(ProductCategory.fromStorageKeyOrNull("مستحضرات تجميل"))
    }

    @Test
    fun nineToyProducts_show9InToysAnd0InStationery_exactUserBugScenario() {
        val products = (1..9).map { idx ->
            ProductEntity(
                id = idx.toLong(),
                name = "دببة ودومية رقم $idx",
                category = "ألعاب الأطفال", // with ال, legacy empty categoryId
                wholesalePrice = 1000.0,
                retailPrice = if (idx == 9) 10142.0 else 6000.0, // total profit = 8*5000 + 9142... adjust below
                stockQuantity = 1
            )
        }
        val adjustedProducts = products.mapIndexed { i, p ->
            if (i == 8) p.copy(wholesalePrice = 0.0, retailPrice = 10142.0) // profit 10142
            else p.copy(wholesalePrice = 0.0, retailPrice = 5000.0) // 8 * 5000 = 40000 -> total 50142
        }

        val sections = ShopCategoryMatcher.buildTableSections(
            productCategories = adjustedProducts.map { it.categoryId to it.category },
            shopCategories = emptyList()
        )
        val grouped = adjustedProducts.groupBy {
            ShopCategoryMatcher.resolveProductCategoryId(it.categoryId, it.category, emptyList())
        }

        val stationeryItems = grouped[ProductCategory.STATIONERY.storageKey].orEmpty()
        val toysItems = grouped[ProductCategory.TOYS.storageKey].orEmpty()

        assertEquals(0, stationeryItems.size)
        assertEquals(0.0, stationeryItems.sumOf { it.totalExpectedProfit }, 0.001)
        assertEquals(9, toysItems.size)
        assertEquals(50142.0, toysItems.sumOf { it.totalExpectedProfit }, 0.001)
        assertTrue(sections.any { it.id == ProductCategory.STATIONERY.storageKey })
        assertTrue(sections.any { it.id == ProductCategory.TOYS.storageKey })
    }

    @Test
    fun distinctCategoryIdsWithIdenticalNames_neverMixEvenWhenOrderChanges() {
        val catA = ShopCategory(id = "cat_id_alpha", name = "ألعاب")
        val catB = ShopCategory(id = "cat_id_beta", name = "ألعاب ")

        val p1 = ProductEntity(
            id = 1,
            name = "دمية A",
            category = "ألعاب",
            categoryId = catA.id,
            wholesalePrice = 100.0,
            retailPrice = 250.0,
            stockQuantity = 2
        )
        val p2 = ProductEntity(
            id = 2,
            name = "دمية B",
            category = "ألعاب ",
            categoryId = catB.id,
            wholesalePrice = 100.0,
            retailPrice = 300.0,
            stockQuantity = 1
        )

        val order1 = listOf(catA, catB)
        val order2 = listOf(catB, catA)

        val grouped1 = listOf(p1, p2).groupBy {
            ShopCategoryMatcher.resolveProductCategoryId(it.categoryId, it.category, order1)
        }
        val grouped2 = listOf(p1, p2).groupBy {
            ShopCategoryMatcher.resolveProductCategoryId(it.categoryId, it.category, order2)
        }

        assertEquals(listOf(p1), grouped1[catA.id])
        assertEquals(listOf(p2), grouped1[catB.id])
        assertEquals(listOf(p1), grouped2[catA.id])
        assertEquals(listOf(p2), grouped2[catB.id])
    }

    @Test
    fun customCategoryWithoutShopCategoryDoc_staysSeparateFromStationery() {
        val customProduct = ProductEntity(
            id = 10,
            name = "عطر فاخر",
            category = "عطور",
            wholesalePrice = 500.0,
            retailPrice = 800.0,
            stockQuantity = 4
        )
        val grouped = listOf(customProduct).groupBy {
            ShopCategoryMatcher.resolveProductCategoryId(it.categoryId, it.category, emptyList())
        }
        assertEquals(0, grouped[ProductCategory.STATIONERY.storageKey].orEmpty().size)
        val sections = ShopCategoryMatcher.buildTableSections(
            productCategories = listOf(customProduct.categoryId to customProduct.category),
            shopCategories = emptyList()
        )
        val customSection = sections.firstOrNull { it.label == "عطور" }
        assertEquals(1, grouped[customSection?.id].orEmpty().size)
    }

    @Test
    fun legacyToysProduct_mapsToSingleMatchingShopCategoryByUniqueId() {
        val toysDoc = ShopCategory(id = "fs_toys_99", name = "ألعاب الأطفال")
        val legacyProduct = ProductEntity(
            id = 7,
            name = "سيارة ريموت",
            category = "TOYS",
            categoryId = "",
            wholesalePrice = 500.0,
            retailPrice = 900.0,
            stockQuantity = 3
        )
        val resolvedId = ShopCategoryMatcher.resolveProductCategoryId(
            productCategoryId = legacyProduct.categoryId,
            productCategoryRaw = legacyProduct.category,
            shopCategories = listOf(toysDoc)
        )
        val resolvedLabel = ShopCategoryMatcher.resolveProductCategoryLabel(
            productCategoryId = legacyProduct.categoryId,
            productCategoryRaw = legacyProduct.category,
            shopCategories = listOf(toysDoc)
        )
        assertEquals("fs_toys_99", resolvedId)
        assertEquals("ألعاب الأطفال", resolvedLabel)
    }
}
