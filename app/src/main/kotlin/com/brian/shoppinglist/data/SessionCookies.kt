package com.brian.shoppinglist.data

/**
 * Admin session cookies. The PIN is never stored.
 * Header shape when both values exist: `mx_admin=<value>; mx_device=<value>`.
 */
data class SessionCookies(
    val admin: String? = null,
    val device: String? = null
) {
    fun header(): String? {
        val parts = ArrayList<String>(2)
        if (!admin.isNullOrEmpty()) parts.add("mx_admin=$admin")
        if (!device.isNullOrEmpty()) parts.add("mx_device=$device")
        return if (parts.isEmpty()) null else parts.joinToString(separator = "; ")
    }

    fun applySetCookies(headers: List<String>): SessionCookies {
        var admin = this.admin
        var device = this.device
        for (header in headers) {
            val pair = header.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val name = pair.substring(0, eq).trim()
            val value = pair.substring(eq + 1).trim()
            when (name) {
                ADMIN -> admin = value
                DEVICE -> device = value
            }
        }
        return SessionCookies(admin = admin, device = device)
    }

    private companion object {
        const val ADMIN = "mx_admin"
        const val DEVICE = "mx_device"
    }
}
