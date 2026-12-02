package com.brian.shoppinglist.push

sealed class PushMessage {
    data class BarStatus(
        val status: String,
        val openUntil: String,
        val sentAt: String
    ) : PushMessage()

    data class ShoppingUpdated(val sentAt: String) : PushMessage()

    data object Ignored : PushMessage()

    companion object {
        const val TYPE_BAR_STATUS = "bar_status"
        const val TYPE_SHOPPING_UPDATED = "shopping_updated"
        const val STATUS_OPEN = "open"
        const val STATUS_CLOSED = "closed"

        fun parse(data: Map<String, String>): PushMessage {
            return when (data["type"]?.trim()) {
                TYPE_BAR_STATUS -> {
                    val status = data["status"]?.trim().orEmpty()
                    if (status != STATUS_OPEN && status != STATUS_CLOSED) return Ignored
                    BarStatus(
                        status = status,
                        openUntil = data["openUntil"]?.trim().orEmpty(),
                        sentAt = data["sentAt"]?.trim().orEmpty()
                    )
                }
                TYPE_SHOPPING_UPDATED -> ShoppingUpdated(
                    sentAt = data["sentAt"]?.trim().orEmpty()
                )
                else -> Ignored
            }
        }

        fun route(message: PushMessage): PushRoute = when (message) {
            is BarStatus -> PushRoute.ApplyBar
            is ShoppingUpdated -> PushRoute.RefreshShopping
            Ignored -> PushRoute.Ignore
        }
    }
}

enum class PushRoute {
    ApplyBar,
    RefreshShopping,
    Ignore
}
