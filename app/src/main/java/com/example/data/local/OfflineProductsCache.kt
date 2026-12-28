package com.example.data.local

import com.example.data.model.ShopCategory
import com.example.data.model.UserRole
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Durable, role-and-shop-isolated local mirror for products and categories.
 *
 * Keeps Cashier and Manager product catalogs browseable even when Firestore's
 * daily quota (RESOURCE_EXHAUSTED) is exceeded or its internal LRU query cache
 * is empty/evicted. Uses DataOutputStream/DataInputStream (UTF-8 safe, zero
 * external dependencies, no Room schema migration) with atomic temp-file writes.
 *
 * Security invariants:
 * - Separate files per (shopId, role) with strict filename sanitization and
 *   canonical-path confinement inside baseDir/offline_cache/.
 * - For UserRole.CASHIER, wholesalePrice is always persisted as 0.0 so Manager
 *   cost data is never written to Cashier cache files.
 */
class OfflineProductsCache(baseDir: File) {

    private val cacheDir = File(baseDir, CACHE_SUBDIR).apply { mkdirs() }
    private val lock = Any()

    private fun sanitizeSegment(raw: String): String =
        raw.trim().replace(UNSAFE_CHARS_REGEX, "_").take(80).ifEmpty { "default" }

    private fun confinedFile(fileName: String): File {
        val dirCanonical = cacheDir.canonicalFile
        val candidate = File(dirCanonical, fileName).canonicalFile
        val dirPrefix = dirCanonical.path.trimEnd(File.separatorChar) + File.separatorChar
        require(candidate.path.startsWith(dirPrefix)) {
            "Cache path escapes cache directory"
        }
        return candidate
    }

    private fun productsFile(shopId: String, role: UserRole): File =
        confinedFile("products_${sanitizeSegment(shopId)}_${sanitizeSegment(role.firestoreKey)}.bin")

    private fun categoriesFile(shopId: String): File =
        confinedFile("categories_${sanitizeSegment(shopId)}.bin")

    fun saveProducts(shopId: String, role: UserRole, products: List<ProductEntity>) {
        if (shopId.isBlank()) return
        synchronized(lock) {
            runCatching {
                cacheDir.mkdirs()
                val target = productsFile(shopId, role)
                val tmp = confinedFile("${target.name}.tmp")
                DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                    out.writeInt(PRODUCTS_MAGIC)
                    out.writeInt(FORMAT_VERSION)
                    out.writeInt(products.size)
                    products.forEach { p ->
                        out.writeLong(p.id)
                        out.writeUTF(p.name)
                        out.writeUTF(p.category)
                        out.writeDouble(if (role.canViewProfits) p.wholesalePrice else 0.0)
                        out.writeDouble(p.retailPrice)
                        out.writeInt(p.stockQuantity)
                        out.writeUTF(p.barcode)
                        writeNullableString(out, p.imagePath)
                        writeNullableString(out, p.imageUrl)
                        writeNullableString(out, p.imageBase64?.takeIf { ProductEntity.isValidBase64Image(it) })
                        out.writeLong(p.updatedAt)
                        out.writeInt(p.packSize)
                        out.writeDouble(p.packPrice)
                        out.writeUTF(p.addedBy)
                        out.writeUTF(p.addedByName)
                        out.writeUTF(p.unit)
                        out.writeUTF(p.description)
                        out.writeBoolean(p.isAvailableForSale)
                        out.writeLong(p.createdAt)
                        out.writeDouble(p.wholesaleSalePrice)
                        out.writeInt(p.purchasePackSize)
                        out.writeDouble(p.purchasePackPrice)
                        out.writeUTF(p.purchaseUnitLabel)
                        out.writeUTF(p.categoryId)
                    }
                    out.flush()
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            }
        }
    }

    fun loadProducts(shopId: String, role: UserRole): List<ProductEntity> {
        if (shopId.isBlank()) return emptyList()
        synchronized(lock) {
            return runCatching {
                val target = productsFile(shopId, role)
                if (!target.exists() || target.length() == 0L) return@runCatching emptyList()
                DataInputStream(BufferedInputStream(FileInputStream(target))).use { input ->
                    val magic = input.readInt()
                    val version = input.readInt()
                    if (magic != PRODUCTS_MAGIC || version != FORMAT_VERSION) {
                        return@use emptyList()
                    }
                    val count = input.readInt()
                    if (count !in 0..MAX_CACHED_ITEMS) return@use emptyList()
                    ArrayList<ProductEntity>(count).apply {
                        repeat(count) {
                            val id = input.readLong()
                            val name = input.readUTF()
                            val category = input.readUTF()
                            val rawWholesale = input.readDouble()
                            val retailPrice = input.readDouble()
                            val stockQuantity = input.readInt()
                            val barcode = input.readUTF()
                            val imagePath = readNullableString(input)
                            val imageUrl = readNullableString(input)
                            val imageBase64 = readNullableString(input)
                            val updatedAt = input.readLong()
                            val packSize = input.readInt()
                            val packPrice = input.readDouble()
                            val addedBy = input.readUTF()
                            val addedByName = input.readUTF()
                            val unit = input.readUTF()
                            val description = input.readUTF()
                            val isAvailableForSale = input.readBoolean()
                            val createdAt = input.readLong()
                            val wholesaleSalePrice = input.readDouble()
                            val purchasePackSize = input.readInt()
                            val purchasePackPrice = input.readDouble()
                            val purchaseUnitLabel = input.readUTF()
                            val categoryId = input.readUTF()
                            add(
                                ProductEntity(
                                    id = id,
                                    name = name,
                                    category = category,
                                    wholesalePrice = if (role.canViewProfits) rawWholesale else 0.0,
                                    retailPrice = retailPrice,
                                    stockQuantity = stockQuantity,
                                    barcode = barcode,
                                    imagePath = imagePath,
                                    imageUrl = imageUrl,
                                    imageBase64 = imageBase64,
                                    updatedAt = updatedAt,
                                    packSize = packSize,
                                    packPrice = packPrice,
                                    addedBy = addedBy,
                                    addedByName = addedByName,
                                    unit = unit,
                                    description = description,
                                    isAvailableForSale = isAvailableForSale,
                                    createdAt = createdAt,
                                    wholesaleSalePrice = wholesaleSalePrice,
                                    purchasePackSize = purchasePackSize,
                                    purchasePackPrice = purchasePackPrice,
                                    purchaseUnitLabel = purchaseUnitLabel,
                                    categoryId = categoryId
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    fun saveCategories(shopId: String, categories: List<ShopCategory>) {
        if (shopId.isBlank()) return
        synchronized(lock) {
            runCatching {
                cacheDir.mkdirs()
                val target = categoriesFile(shopId)
                val tmp = confinedFile("${target.name}.tmp")
                DataOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { out ->
                    out.writeInt(CATEGORIES_MAGIC)
                    out.writeInt(FORMAT_VERSION)
                    out.writeInt(categories.size)
                    categories.forEach { cat ->
                        out.writeUTF(cat.id)
                        out.writeUTF(cat.name)
                        out.writeUTF(cat.createdBy)
                        out.writeLong(cat.createdAtMillis)
                    }
                    out.flush()
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            }
        }
    }

    fun loadCategories(shopId: String): List<ShopCategory> {
        if (shopId.isBlank()) return emptyList()
        synchronized(lock) {
            return runCatching {
                val target = categoriesFile(shopId)
                if (!target.exists() || target.length() == 0L) return@runCatching emptyList()
                DataInputStream(BufferedInputStream(FileInputStream(target))).use { input ->
                    val magic = input.readInt()
                    val version = input.readInt()
                    if (magic != CATEGORIES_MAGIC || version != FORMAT_VERSION) {
                        return@use emptyList()
                    }
                    val count = input.readInt()
                    if (count !in 0..MAX_CACHED_ITEMS) return@use emptyList()
                    ArrayList<ShopCategory>(count).apply {
                        repeat(count) {
                            add(
                                ShopCategory(
                                    id = input.readUTF(),
                                    name = input.readUTF(),
                                    createdBy = input.readUTF(),
                                    createdAtMillis = input.readLong()
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }
    }

    fun clearProducts(shopId: String) {
        if (shopId.isBlank()) return
        synchronized(lock) {
            UserRole.entries.forEach { role ->
                runCatching { productsFile(shopId, role).delete() }
            }
        }
    }

    fun clearShop(shopId: String) {
        if (shopId.isBlank()) return
        synchronized(lock) {
            clearProducts(shopId)
            runCatching { categoriesFile(shopId).delete() }
        }
    }

    // Supports strings > 64KB (unlike DataOutputStream.writeUTF which throws UTFDataFormatException at 65,535 bytes!)
    private fun writeNullableString(out: DataOutputStream, value: String?) {
        if (value == null) {
            out.writeInt(-1)
        } else {
            val bytes = value.toByteArray(Charsets.UTF_8)
            out.writeInt(bytes.size)
            if (bytes.isNotEmpty()) out.write(bytes)
        }
    }

    private fun readNullableString(input: DataInputStream): String? {
        val len = input.readInt()
        if (len < 0) return null
        if (len == 0) return ""
        if (len > MAX_STRING_BYTES) throw IllegalStateException("Cached string exceeds safety limit")
        val bytes = ByteArray(len)
        input.readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }

    companion object {
        private const val CACHE_SUBDIR = "offline_cache"
        private const val PRODUCTS_MAGIC = 0x414C5031 // "ALP1"
        private const val CATEGORIES_MAGIC = 0x414C4331 // "ALC1"
        private const val FORMAT_VERSION = 1
        private const val MAX_CACHED_ITEMS = 20_000
        private const val MAX_STRING_BYTES = 1_500_000
        private val UNSAFE_CHARS_REGEX = Regex("[^a-zA-Z0-9_\\-]")
    }
}
