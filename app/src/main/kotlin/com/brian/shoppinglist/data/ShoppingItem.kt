package com.brian.shoppinglist.data

data class ShoppingItem(
    val id: String,
    val label: String,
    val done: Boolean,
    val doubleCheck: Boolean
)
