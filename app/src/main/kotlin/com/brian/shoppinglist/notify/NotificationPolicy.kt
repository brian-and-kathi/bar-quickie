package com.brian.shoppinglist.notify

import com.brian.shoppinglist.data.ShoppingItem

data class NotificationPlan(
    val show: Boolean,
    val toBuyCount: Int,
    val collapsedText: String,
    val rows: List<ShoppingItem>,
    val remainder: Int,
    val moreText: String?,
    val offerPurchased: Boolean
)

object NotificationPolicy {
    const val MAX_ROWS = 6
    const val READY_TO_MARK_PURCHASED = "Ready to mark purchased"

    fun plan(items: List<ShoppingItem>): NotificationPlan {
        if (items.isEmpty()) {
            return NotificationPlan(
                show = false,
                toBuyCount = 0,
                collapsedText = "",
                rows = emptyList(),
                remainder = 0,
                moreText = null,
                offerPurchased = false
            )
        }
        val toBuy = items.filter { !it.done }
        val inCart = items.filter { it.done }
        val ordered = toBuy + inCart
        val rows = ordered.take(MAX_ROWS)
        val remainder = (ordered.size - rows.size).coerceAtLeast(0)
        return NotificationPlan(
            show = true,
            toBuyCount = toBuy.size,
            collapsedText = collapsedText(toBuy),
            rows = rows,
            remainder = remainder,
            moreText = if (remainder == 0) null else "$remainder more",
            offerPurchased = inCart.isNotEmpty()
        )
    }

    private fun collapsedText(toBuy: List<ShoppingItem>): String {
        if (toBuy.isEmpty()) return READY_TO_MARK_PURCHASED
        val head = if (toBuy.size == 1) "1 to buy" else "${toBuy.size} to buy"
        return "$head, ${shortLabels(toBuy.map { it.label })}"
    }

    /** Keep the collapsed line short. The first label is always included. */
    private fun shortLabels(labels: List<String>, max: Int = 80): String {
        if (labels.isEmpty()) return ""
        val kept = ArrayList<String>()
        var length = 0
        for (label in labels) {
            val piece = if (kept.isEmpty()) label.length else 2 + label.length
            if (kept.isNotEmpty() && length + piece > max) {
                return kept.joinToString(", ") + "…"
            }
            kept.add(label)
            length += piece
        }
        return kept.joinToString(", ")
    }
}
