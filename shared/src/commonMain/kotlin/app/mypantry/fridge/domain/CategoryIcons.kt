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

/**
 * A meal idea's icon: the category icon of its main ingredient (meat or fish, veg, bread, salad, a
 * drink). Null = the generic fork-and-knife icon, for mixed dishes whose main part has no clear icon
 * (eggs, rice, noodles, pasta, oats, pancakes: the dairy carton would mislead for eggs).
 */
fun recipeIconFor(recipeName: String): CategoryIcon? = recipeIcons[recipeName.trim().lowercase()]

private val recipeIcons: Map<String, CategoryIcon> = mapOf(
    "Spaghetti bolognese" to CategoryIcon.Meat,
    "Chicken stir-fry" to CategoryIcon.Meat,
    "Sausage and mash" to CategoryIcon.Meat,
    "Fish, rice and greens" to CategoryIcon.Meat,
    "Chilli con carne" to CategoryIcon.Meat,
    "Fajitas" to CategoryIcon.Meat,
    "Jacket potato" to CategoryIcon.Carrot,
    "Veg curry" to CategoryIcon.Carrot,
    "Beans on toast" to CategoryIcon.Bread,
    "Cheese toastie" to CategoryIcon.Bread,
    "BLT sandwich" to CategoryIcon.Bread,
    "Greek salad" to CategoryIcon.Salad,
    "Fruit smoothie" to CategoryIcon.Cup,
).mapKeys { it.key.lowercase() }
