package app.mypantry.fridge.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImageLinksTest {
    @Test fun openFoodFactsHttpsOnly() {
        assertTrue(ImageLinks.isAllowed("https://images.openfoodfacts.org/images/products/500/0128/front_en.4.400.jpg"))
        assertTrue(ImageLinks.isAllowed("https://static.openfoodfacts.org/images/products/123/front.jpg"))
        assertTrue(ImageLinks.isAllowed("https://IMAGES.openfoodfacts.org/x.jpg"))
    }

    @Test fun everythingElseIsRefused() {
        listOf(
            "http://images.openfoodfacts.org/x.jpg", // not https
            "https://example.com/x.jpg",
            "https://images.openfoodfacts.org.evil.com/x.jpg", // look-alike host
            "https://evil.com/images.openfoodfacts.org/x.jpg",
            "https://images.openfoodfacts.org@evil.com/x.jpg", // user-info trick
            "https://images.openfoodfacts.org:8443/x.jpg", // port
            "https://images.openfoodfacts.org\\@evil.com/x.jpg",
            "https://openfoodfacts.org/x.jpg",
            "ftp://images.openfoodfacts.org/x.jpg",
            "", "https://",
        ).forEach { assertFalse(ImageLinks.isAllowed(it), it) }
    }
}
