package com.example.data.model

data class StockAdjustment(
    val id: String = "",
    val productId: Long = 0L,
    val productDocId: String = "",
    val productName: String = "",
    val previousQuantity: Int = 0,
    val newQuantity: Int = 0,
    val delta: Int = 0,
    val adjustedByUid: String = "",
    val adjustedByName: String = "",
    val reason: String = "",
    val createdAtMillis: Long = 0L
)
