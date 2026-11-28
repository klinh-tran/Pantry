package app.mypantry.fridge

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform