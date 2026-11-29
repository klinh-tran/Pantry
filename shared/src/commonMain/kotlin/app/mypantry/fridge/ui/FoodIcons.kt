package app.mypantry.fridge.ui

import androidx.compose.ui.graphics.vector.ImageVector
import app.mypantry.fridge.domain.ItemIcon

/**
 * Food line icons for items without a photo ([app.mypantry.fridge.domain.itemIconFor]): the same
 * hand-drawn style as [LineIcons] (24 x 24 grid, one stroke weight, round caps, no fill). Generic
 * shapes only, never a brand's logo or packaging. Room mode's own food drawings are separate (RoomArt).
 */
object FoodIcons {
    val Apple: ImageVector by lazy {
        icon("Apple") {
            line {
                moveTo(12f, 7.5f); curveTo(9f, 5.8f, 4.5f, 6.8f, 4.5f, 12f); curveTo(4.5f, 16.8f, 8f, 21f, 10.5f, 20.5f)
                quadTo(12f, 20f, 13.5f, 20.5f); curveTo(16f, 21f, 19.5f, 16.8f, 19.5f, 12f); curveTo(19.5f, 6.8f, 15f, 5.8f, 12f, 7.5f); close()
            }
            line { moveTo(12f, 7.5f); quadTo(12f, 5f, 13.5f, 3f) }
            line { moveTo(13f, 5.2f); curveTo(14.5f, 3.6f, 17f, 3.6f, 17.6f, 4.6f); curveTo(16.6f, 6.1f, 14.5f, 6.2f, 13f, 5.2f); close() }
        }
    }

    /** Lemons, limes, oranges, satsumas. */
    val Lemon: ImageVector by lazy {
        icon("Lemon") {
            line {
                moveTo(4f, 12f); curveTo(4f, 8f, 8f, 5.5f, 12f, 5.5f); curveTo(16f, 5.5f, 20f, 8f, 20f, 12f)
                curveTo(20f, 16f, 16f, 18.5f, 12f, 18.5f); curveTo(8f, 18.5f, 4f, 16f, 4f, 12f); close()
            }
            line { moveTo(4f, 12f); lineTo(2.5f, 12f); moveTo(20f, 12f); lineTo(21.5f, 12f) }
            line { moveTo(8f, 10f); quadTo(9f, 8.6f, 10.6f, 8.3f) }
        }
    }

    /** Cherries, berries, grapes. */
    val Cherry: ImageVector by lazy {
        icon("Cherry") {
            line { circle(7.5f, 16.5f, 3.5f) }
            line { circle(16.5f, 17f, 3.5f) }
            line { moveTo(7.5f, 13f); quadTo(9f, 7f, 14f, 4f); moveTo(16.5f, 13.5f); quadTo(15.8f, 8f, 14f, 4f) }
            line { moveTo(14f, 4f); curveTo(16f, 2.5f, 19f, 3f, 19.5f, 4.5f); curveTo(17.5f, 5.5f, 15.5f, 5.3f, 14f, 4f); close() }
        }
    }

    val Mushroom: ImageVector by lazy {
        icon("Mushroom") {
            line { moveTo(3.5f, 12f); curveTo(3.5f, 7f, 7.5f, 4f, 12f, 4f); curveTo(16.5f, 4f, 20.5f, 7f, 20.5f, 12f); close() }
            line { moveTo(9f, 12f); lineTo(9f, 18.5f); quadTo(9f, 20.5f, 11f, 20.5f); lineTo(13f, 20.5f); quadTo(15f, 20.5f, 15f, 18.5f); lineTo(15f, 12f) }
            line { circle(9f, 8.2f, 0.5f); circle(14.5f, 7.6f, 0.5f); circle(12f, 9.8f, 0.4f) }
        }
    }

    /** Peppers and chillies. */
    val Pepper: ImageVector by lazy {
        icon("Pepper") {
            line {
                moveTo(16.5f, 6.5f); curveTo(19f, 8f, 18.8f, 12f, 15.5f, 15.5f); curveTo(12.5f, 18.6f, 8.5f, 20.5f, 4.5f, 20.5f)
                curveTo(7.5f, 18.5f, 10f, 15.5f, 11.5f, 12f); curveTo(13f, 8.5f, 14.3f, 5.6f, 16.5f, 6.5f); close()
            }
            line { moveTo(16.5f, 6.5f); quadTo(17.2f, 4.2f, 19.5f, 3f) }
        }
    }

    /** Lettuce, spinach, kale, herbs. */
    val Leaf: ImageVector by lazy {
        icon("Leaf") {
            line { moveTo(5f, 19f); curveTo(5f, 10f, 10f, 4.5f, 19.5f, 4.5f); curveTo(19.5f, 14f, 14f, 19f, 5f, 19f); close() }
            line { moveTo(3.5f, 20.5f); lineTo(14.5f, 9.5f) }
        }
    }

    val Fish: ImageVector by lazy {
        icon("Fish") {
            line {
                moveTo(3f, 12f); curveTo(6f, 7f, 13f, 6f, 17f, 10f); lineTo(21f, 7f); lineTo(21f, 17f); lineTo(17f, 14f)
                curveTo(13f, 18f, 6f, 17f, 3f, 12f); close()
            }
            line { circle(7.8f, 11.2f, 0.5f) }
        }
    }

    val Egg: ImageVector by lazy {
        icon("Egg") {
            line {
                moveTo(12f, 3.5f); curveTo(8f, 3.5f, 5.5f, 9.5f, 5.5f, 14f); curveTo(5.5f, 18f, 8.5f, 20.5f, 12f, 20.5f)
                curveTo(15.5f, 20.5f, 18.5f, 18f, 18.5f, 14f); curveTo(18.5f, 9.5f, 16f, 3.5f, 12f, 3.5f); close()
            }
        }
    }

    /** Cheese and butter: a wedge with holes. */
    val Cheese: ImageVector by lazy {
        icon("Cheese") {
            line { moveTo(3.5f, 11f); lineTo(20.5f, 11f); lineTo(20.5f, 18f); lineTo(3.5f, 18f); close() }
            line { moveTo(3.5f, 11f); lineTo(16f, 5.5f); lineTo(20.5f, 11f) }
            line { circle(8f, 14.5f, 1f); circle(14.5f, 15f, 1.2f) }
        }
    }

    /** Cakes, muffins, pastries: a cupcake. */
    val Cake: ImageVector by lazy {
        icon("Cake") {
            line { moveTo(6f, 12f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(18f, 12f) }
            line {
                moveTo(5.5f, 12f); curveTo(3.8f, 12f, 3.8f, 9f, 6.5f, 8.5f); curveTo(7f, 6f, 9.5f, 5f, 11f, 6f)
                curveTo(12f, 4f, 15.5f, 4f, 16.5f, 6.5f); curveTo(19.2f, 6.5f, 20.2f, 10f, 18.5f, 12f); close()
            }
            line { moveTo(10f, 12f); lineTo(10.5f, 20f); moveTo(14f, 12f); lineTo(13.5f, 20f) }
        }
    }

    /** Pizza and ready meals: a slice. */
    val Pizza: ImageVector by lazy {
        icon("Pizza") {
            line { moveTo(3.5f, 5.5f); quadTo(12f, 1.5f, 20.5f, 5.5f); lineTo(12f, 21.5f); close() }
            line { moveTo(5.2f, 8.6f); quadTo(12f, 5.2f, 18.8f, 8.6f) }
            line { circle(10f, 11f, 1.1f); circle(14f, 12.5f, 1.1f); circle(12f, 16f, 0.8f) }
        }
    }

    /** Ice cream and lollies: a cone. */
    val IceCream: ImageVector by lazy {
        icon("IceCream") {
            line {
                moveTo(6.5f, 10f); curveTo(5.3f, 10f, 5f, 8.8f, 5.6f, 8f); curveTo(6f, 5f, 9f, 3.5f, 12f, 3.5f)
                curveTo(15f, 3.5f, 18f, 5f, 18.4f, 8f); curveTo(19f, 8.8f, 18.7f, 10f, 17.5f, 10f); close()
            }
            line { moveTo(7f, 10f); lineTo(12f, 21f); lineTo(17f, 10f) }
            line { moveTo(9f, 13.5f); lineTo(15.4f, 13.5f) }
        }
    }

    /** Soup, tinned meals, beans, tinned tomatoes: a tin. */
    val Soup: ImageVector by lazy {
        icon("Soup") {
            line {
                moveTo(5.5f, 6f); curveTo(5.5f, 4.4f, 8.4f, 3.5f, 12f, 3.5f); curveTo(15.6f, 3.5f, 18.5f, 4.4f, 18.5f, 6f)
                curveTo(18.5f, 7.6f, 15.6f, 8.5f, 12f, 8.5f); curveTo(8.4f, 8.5f, 5.5f, 7.6f, 5.5f, 6f); close()
            }
            line { moveTo(5.5f, 6f); lineTo(5.5f, 18f); curveTo(5.5f, 19.6f, 8.4f, 20.5f, 12f, 20.5f); curveTo(15.6f, 20.5f, 18.5f, 19.6f, 18.5f, 18f); lineTo(18.5f, 6f) }
            line { moveTo(5.5f, 11f); curveTo(5.5f, 12.6f, 8.4f, 13.5f, 12f, 13.5f); curveTo(15.6f, 13.5f, 18.5f, 12.6f, 18.5f, 11f) }
            line { moveTo(5.5f, 15f); curveTo(5.5f, 16.6f, 8.4f, 17.5f, 12f, 17.5f); curveTo(15.6f, 17.5f, 18.5f, 16.6f, 18.5f, 15f) }
        }
    }

    /** Rice, pasta, noodles: a bowl with chopsticks. */
    val Bowl: ImageVector by lazy {
        icon("Bowl") {
            line { moveTo(3.5f, 12f); lineTo(20.5f, 12f); curveTo(20.5f, 16.5f, 16.8f, 20f, 12f, 20f); curveTo(7.2f, 20f, 3.5f, 16.5f, 3.5f, 12f); close() }
            line { moveTo(12.5f, 12f); lineTo(18.5f, 3f); moveTo(15f, 12f); lineTo(21f, 5f) }
            line { moveTo(6.5f, 12f); quadTo(7.5f, 10f, 9f, 12f) }
        }
    }

    /** Flour, oats, cereal, porridge: an ear of wheat. */
    val Wheat: ImageVector by lazy {
        icon("Wheat") {
            line { moveTo(12f, 21f); lineTo(12f, 6f) }
            line { moveTo(12f, 6f); curveTo(10.9f, 5f, 10.9f, 3.2f, 12f, 2.5f); curveTo(13.1f, 3.2f, 13.1f, 5f, 12f, 6f); close() }
            line { moveTo(12f, 10f); curveTo(9.5f, 9.5f, 8.5f, 7.5f, 9f, 5.5f); curveTo(11f, 6f, 12f, 8f, 12f, 10f); close() }
            line { moveTo(12f, 10f); curveTo(14.5f, 9.5f, 15.5f, 7.5f, 15f, 5.5f); curveTo(13f, 6f, 12f, 8f, 12f, 10f); close() }
            line { moveTo(12f, 14.5f); curveTo(9.5f, 14f, 8.5f, 12f, 9f, 10f); curveTo(11f, 10.5f, 12f, 12.5f, 12f, 14.5f); close() }
            line { moveTo(12f, 14.5f); curveTo(14.5f, 14f, 15.5f, 12f, 15f, 10f); curveTo(13f, 10.5f, 12f, 12.5f, 12f, 14.5f); close() }
        }
    }

    /** Oils, vinegar, jars (sauces have the squeezy bottle, [LineIcons.Sauce]). */
    val Bottle: ImageVector by lazy {
        icon("Bottle") {
            line {
                moveTo(10f, 3f); lineTo(14f, 3f); lineTo(14f, 6f); lineTo(15.5f, 8.5f); quadTo(17f, 10f, 17f, 12f); lineTo(17f, 19f)
                quadTo(17f, 21f, 15f, 21f); lineTo(9f, 21f); quadTo(7f, 21f, 7f, 19f); lineTo(7f, 12f); quadTo(7f, 10f, 8.5f, 8.5f); lineTo(10f, 6f); close()
            }
            line { moveTo(10f, 6f); lineTo(14f, 6f) }
            line { moveTo(7f, 13f); lineTo(17f, 13f); moveTo(7f, 17f); lineTo(17f, 17f) }
        }
    }

    /** Juice and squash: a cup with a straw. */
    val JuiceCup: ImageVector by lazy {
        icon("JuiceCup") {
            line { moveTo(6f, 7.5f); lineTo(18f, 7.5f); lineTo(16.6f, 19.8f); quadTo(16.5f, 21f, 15.3f, 21f); lineTo(8.7f, 21f); quadTo(7.5f, 21f, 7.4f, 19.8f); close() }
            line { moveTo(13f, 7.5f); lineTo(15f, 2.5f); lineTo(18f, 2.5f) }
            line { moveTo(6.6f, 12f); lineTo(17.4f, 12f) }
        }
    }

    /** Water and soft drinks: a tumbler. */
    val Glass: ImageVector by lazy {
        icon("Glass") {
            line { moveTo(5.5f, 3.5f); lineTo(18.5f, 3.5f); lineTo(17f, 19.5f); quadTo(16.8f, 21f, 15.3f, 21f); lineTo(8.7f, 21f); quadTo(7.2f, 21f, 7f, 19.5f); close() }
            line { moveTo(6.3f, 10f); quadTo(9f, 9f, 12f, 10f); quadTo(15f, 11f, 17.7f, 10f) }
        }
    }

    /** Beer and cider: a tankard with a head. */
    val Beer: ImageVector by lazy {
        icon("Beer") {
            line { moveTo(5f, 7.5f); lineTo(5f, 19f); quadTo(5f, 20.5f, 6.5f, 20.5f); lineTo(13.5f, 20.5f); quadTo(15f, 20.5f, 15f, 19f); lineTo(15f, 7.5f) }
            line { moveTo(15f, 9.5f); lineTo(17f, 9.5f); quadTo(19f, 9.5f, 19f, 11.5f); lineTo(19f, 14.5f); quadTo(19f, 16.5f, 17f, 16.5f); lineTo(15f, 16.5f) }
            line {
                moveTo(5f, 7.5f); curveTo(4.2f, 5f, 6.5f, 3.6f, 8.2f, 4.8f); curveTo(9.2f, 3.2f, 12f, 3.2f, 12.6f, 4.8f)
                curveTo(14.3f, 4f, 16f, 5.5f, 15f, 7.5f); close()
            }
            line { moveTo(8.5f, 10.5f); lineTo(8.5f, 17f); moveTo(11.5f, 10.5f); lineTo(11.5f, 17f) }
        }
    }

    /** Sweets and chocolate: a wrapped sweet. */
    val Candy: ImageVector by lazy {
        icon("Candy") {
            line { circle(12f, 12f, 4f) }
            line { moveTo(8.2f, 10.8f); lineTo(3.5f, 8.5f); lineTo(4.5f, 12f); lineTo(3.5f, 15.5f); lineTo(8.2f, 13.2f) }
            line { moveTo(15.8f, 10.8f); lineTo(20.5f, 8.5f); lineTo(19.5f, 12f); lineTo(20.5f, 15.5f); lineTo(15.8f, 13.2f) }
            line { moveTo(10.5f, 9f); quadTo(12.5f, 12f, 10.5f, 15f) }
        }
    }

    // ---------- Drawn by hand for this set ----------

    val Banana: ImageVector by lazy {
        icon("Banana") {
            line {
                moveTo(4.5f, 6.5f); curveTo(5f, 15f, 11f, 20.5f, 20f, 17.5f); curveTo(20.6f, 16.6f, 20f, 15.6f, 19f, 15.6f)
                curveTo(12.5f, 16.5f, 8f, 12.5f, 7f, 6.5f); close()
            }
            line { moveTo(5.7f, 6.5f); lineTo(5.5f, 4.5f) }
            line { moveTo(8.5f, 11.5f); quadTo(11f, 15f, 15f, 16.3f) }
        }
    }

    val Tomato: ImageVector by lazy {
        icon("Tomato") {
            line {
                moveTo(12f, 6.5f); curveTo(17f, 6.5f, 20.5f, 9.5f, 20.5f, 13.5f); curveTo(20.5f, 17.8f, 16.8f, 20.5f, 12f, 20.5f)
                curveTo(7.2f, 20.5f, 3.5f, 17.8f, 3.5f, 13.5f); curveTo(3.5f, 9.5f, 7f, 6.5f, 12f, 6.5f); close()
            }
            line { moveTo(8f, 6.2f); lineTo(10.6f, 8f); lineTo(12f, 5.6f); lineTo(13.4f, 8f); lineTo(16f, 6.2f) }
            line { moveTo(12f, 5.6f); lineTo(12f, 3f) }
        }
    }

    val Onion: ImageVector by lazy {
        icon("Onion") {
            line {
                moveTo(12f, 4f); curveTo(12f, 6.5f, 18.5f, 9f, 18.5f, 14f); curveTo(18.5f, 18f, 15.5f, 20.5f, 12f, 20.5f)
                curveTo(8.5f, 20.5f, 5.5f, 18f, 5.5f, 14f); curveTo(5.5f, 9f, 12f, 6.5f, 12f, 4f); close()
            }
            line { moveTo(12f, 7.5f); curveTo(9.5f, 10f, 9f, 15.5f, 12f, 20.5f); moveTo(12f, 7.5f); curveTo(14.5f, 10f, 15f, 15.5f, 12f, 20.5f) }
            line { moveTo(12f, 4f); lineTo(12f, 2.5f) }
        }
    }

    val Potato: ImageVector by lazy {
        icon("Potato") {
            line {
                moveTo(3.5f, 12.5f); curveTo(3.2f, 8.5f, 7f, 6.3f, 11.5f, 6.8f); curveTo(13.5f, 7f, 14.5f, 6f, 16.5f, 6.3f)
                curveTo(19.5f, 6.8f, 21f, 9.5f, 20.5f, 12.8f); curveTo(20f, 16.5f, 16.5f, 18.3f, 12f, 17.8f)
                curveTo(10f, 17.6f, 9f, 18.4f, 7f, 18f); curveTo(4.8f, 17.5f, 3.7f, 15.2f, 3.5f, 12.5f); close()
            }
            line { circle(7.2f, 14f, 0.45f); circle(12.5f, 9.6f, 0.45f); circle(17f, 13.6f, 0.45f); circle(10.8f, 15.3f, 0.35f) }
        }
    }

    val Broccoli: ImageVector by lazy {
        icon("Broccoli") {
            line {
                moveTo(7f, 12f); curveTo(4f, 12f, 3.5f, 8f, 6.5f, 7f); curveTo(6.5f, 4f, 10f, 3f, 12f, 5f)
                curveTo(14f, 3f, 17.5f, 4f, 17.5f, 7f); curveTo(20.5f, 8f, 20f, 12f, 17f, 12f); close()
            }
            line { moveTo(9.5f, 12f); lineTo(10.5f, 20.5f); lineTo(13.5f, 20.5f); lineTo(14.5f, 12f) }
            line { moveTo(12f, 12f); lineTo(12f, 16f) }
        }
    }

    val Avocado: ImageVector by lazy {
        icon("Avocado") {
            line {
                moveTo(12f, 3f); curveTo(9f, 3f, 7.8f, 6.5f, 6.8f, 10f); curveTo(5.3f, 14.5f, 6.5f, 21f, 12f, 21f)
                curveTo(17.5f, 21f, 18.7f, 14.5f, 17.2f, 10f); curveTo(16.2f, 6.5f, 15f, 3f, 12f, 3f); close()
            }
            line { circle(12f, 14.5f, 3f) }
        }
    }

    /** The drawing for each food icon (some share the category drawings). */
    fun of(icon: ItemIcon): ImageVector = when (icon) {
        ItemIcon.Apple -> Apple
        ItemIcon.Lemon -> Lemon
        ItemIcon.Cherry -> Cherry
        ItemIcon.Carrot -> LineIcons.Carrot
        ItemIcon.Mushroom -> Mushroom
        ItemIcon.Pepper -> Pepper
        ItemIcon.Leaf -> Leaf
        ItemIcon.Salad -> LineIcons.Salad
        ItemIcon.Meat -> LineIcons.Meat
        ItemIcon.Fish -> Fish
        ItemIcon.Milk -> LineIcons.Milk
        ItemIcon.Egg -> Egg
        ItemIcon.Cheese -> Cheese
        ItemIcon.Bread -> LineIcons.Bread
        ItemIcon.Cake -> Cake
        ItemIcon.Cookie -> LineIcons.Cookie
        ItemIcon.Pizza -> Pizza
        ItemIcon.IceCream -> IceCream
        ItemIcon.Snowflake -> LineIcons.Snowflake
        ItemIcon.Soup -> Soup
        ItemIcon.Bowl -> Bowl
        ItemIcon.Wheat -> Wheat
        ItemIcon.Bottle -> Bottle
        ItemIcon.SauceBottle -> LineIcons.Sauce
        ItemIcon.Coffee -> LineIcons.Cup // the steaming mug
        ItemIcon.Cup -> JuiceCup
        ItemIcon.Glass -> Glass
        ItemIcon.Beer -> Beer
        ItemIcon.Candy -> Candy
        ItemIcon.Banana -> Banana
        ItemIcon.Tomato -> Tomato
        ItemIcon.Onion -> Onion
        ItemIcon.Potato -> Potato
        ItemIcon.Broccoli -> Broccoli
        ItemIcon.Avocado -> Avocado
    }
}
