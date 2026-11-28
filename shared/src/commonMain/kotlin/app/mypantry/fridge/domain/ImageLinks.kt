package app.mypantry.fridge.domain

/**
 * Product images may only come from Open Food Facts over https (hard rule 3: no other network
 * destinations). Checked when saving a product and when importing a backup.
 */
object ImageLinks {
    private val allowedHosts = setOf("images.openfoodfacts.org", "static.openfoodfacts.org")

    fun isAllowed(url: String): Boolean {
        if (!url.startsWith("https://") || url.length > 500) return false
        val authority = url.removePrefix("https://").takeWhile { it != '/' && it != '?' && it != '#' }
        // No user info ("host@evil.com"), no port, no backslash tricks: just a known host name.
        if (authority.any { it == '@' || it == ':' || it == '\\' || it.isWhitespace() }) return false
        return authority.lowercase() in allowedHosts
    }
}
