package app.mypantry.fridge.domain

/** The line icon of a built-in category. */
enum class CategoryIcon { Carrot, Meat, Milk, Bread, Salad, Snowflake, Boxes, Cookie, Cup, Dots }

private val builtInIcons: Map<String, CategoryIcon> = mapOf(
    CategoryNames.FRUIT_VEG to CategoryIcon.Carrot,
    CategoryNames.MEAT_FISH to CategoryIcon.Meat,
    CategoryNames.DAIRY to CategoryIcon.Milk,
    CategoryNames.BAKERY to CategoryIcon.Bread,
    CategoryNames.READY to CategoryIcon.Salad,
    CategoryNames.FROZEN to CategoryIcon.Snowflake,
    CategoryNames.CUPBOARD to CategoryIcon.Boxes,
    CategoryNames.SNACKS to CategoryIcon.Cookie,
    CategoryNames.DRINKS to CategoryIcon.Cup,
    CategoryNames.OTHER to CategoryIcon.Dots,
).mapKeys { it.key.lowercase() }

/**
 * The line icon for one of the 10 built-in categories, found by its name (the seeded names; ids
 * change after "Clear all data" or a restore, names don't), never from the stored emoji. Null for
 * a category the user added: it keeps showing its own emoji.
 */
fun categoryIconFor(name: String): CategoryIcon? = builtInIcons[name.trim().lowercase()]

/**
 * What an item without a picture shows instead ([hasPicture] = an image or photo will load): a
 * built-in category's line icon, or null for its stored emoji (a category the user added, or none).
 */
fun noPhotoIcon(hasPicture: Boolean, categoryName: String?): CategoryIcon? =
    if (hasPicture || categoryName == null) null else categoryIconFor(categoryName)
