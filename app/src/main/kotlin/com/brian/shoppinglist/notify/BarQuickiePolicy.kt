package com.brian.shoppinglist.notify

import com.brian.shoppinglist.data.BarStatusKind

data class BarLink(val label: String, val url: String)

enum class ShoppingSignal {
    NonEmpty,
    Empty,
    NeedsSignIn,
    /** Signed out with no fresh 401. Cancel the list only. */
    DropList,
    /** Shopping call failed. Leave that notification alone unless the bar hides it. */
    Leave
}

data class NoticeDecision(
    val postBar: Boolean,
    val suppressShopping: Boolean,
    val postShopping: Boolean,
    val postSignIn: Boolean,
    val clearShopping: Boolean,
    val dropList: Boolean
)

object BarQuickiePolicy {
    const val CHANNEL_ID = "bar_quickie"
    const val COLLAPSED_TEXT = "The bar is open. The links are here."

    val links: List<BarLink> = listOf(
        BarLink("Guest menu", "https://speakeasy.brianandkathi.com/menu"),
        BarLink("Stock", "https://speakeasy.brianandkathi.com/admin"),
        BarLink("Recipes", "https://speakeasy.brianandkathi.com/admin/recipes"),
        BarLink("Specs", "https://speakeasy.brianandkathi.com/admin/ingredients"),
        BarLink("Bar", "https://speakeasy.brianandkathi.com/admin/establishment"),
        BarLink("Featured", "https://speakeasy.brianandkathi.com/admin/featured"),
        BarLink("Decanters", "https://speakeasy.brianandkathi.com/admin/decanters"),
        BarLink("Shopping list", "https://speakeasy.brianandkathi.com/admin/shop")
    )

    fun showingBar(status: BarStatusKind, previousOpen: Boolean?): Boolean = when (status) {
        BarStatusKind.Open -> true
        BarStatusKind.Closed -> false
        BarStatusKind.Unavailable -> previousOpen == true
    }

    /** Closed, or never stored, keeps the shade empty. Only a stored open bar keeps the links. */
    fun showsForegroundLinks(storedOpen: Boolean?): Boolean = storedOpen == true

    fun decide(
        status: BarStatusKind,
        previousOpen: Boolean?,
        shopping: ShoppingSignal
    ): NoticeDecision {
        val postBar = showingBar(status, previousOpen)
        if (postBar) {
            return NoticeDecision(
                postBar = true,
                suppressShopping = true,
                postShopping = false,
                postSignIn = false,
                clearShopping = false,
                dropList = false
            )
        }
        return NoticeDecision(
            postBar = false,
            suppressShopping = false,
            postShopping = shopping == ShoppingSignal.NonEmpty,
            postSignIn = shopping == ShoppingSignal.NeedsSignIn,
            clearShopping = shopping == ShoppingSignal.Empty,
            dropList = shopping == ShoppingSignal.DropList
        )
    }
}
