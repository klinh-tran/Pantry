package app.mypantry.fridge.data.db

data class SeedCategory(val name: String, val emoji: String)

/** Supermarket walking order; list index = sortOrder. */
val SeedCategories = listOf(
    SeedCategory("Fruit & veg", "🥦"),
    SeedCategory("Meat & fish", "🥩"),
    SeedCategory("Dairy & eggs", "🥛"),
    SeedCategory("Bakery", "🍞"),
    SeedCategory("Fridge ready meals & salad", "🥗"),
    SeedCategory("Frozen", "🧊"),
    SeedCategory("Cupboard", "🥫"),
    SeedCategory("Sauces", "🫙"),
    SeedCategory("Snacks", "🍪"),
    SeedCategory("Drinks", "🧃"),
    SeedCategory("Other", "📦"),
)
