package com.skintclub.odyssey.viewmodels

/** The parts of the alternate Home page, in their default order. [id] is what's saved. */
enum class HomeSection(val id: String, val title: String, val description: String) {
    Featured("featured", "Featured", "Big covers of the newest episodes and podcasts"),
    Shortcuts("shortcuts", "Category buttons", "A row of buttons for albums, episodes and more"),
    Continue("continue", "Continue listening", "Episodes you haven't finished"),
    New("new", "New on the Club", "The newest episodes, podcasts, videos and comics"),
    Banners("banners", "Club banners", "News and promotions from the club"),
    Latest("latest", "Latest episodes", "From the newest albums"),
    ForYou("for_you", "Albums for you", "Albums you haven't played yet"),
    Browse("browse", "Browse", "A tile for every category"),
    ;

    companion object {
        /** The sections in the [saved] order, with any it doesn't have (added since) at the end. */
        fun ordered(saved: String): List<HomeSection> =
            (saved.split(",").mapNotNull { id -> entries.firstOrNull { it.id == id } } + entries).distinct()

        fun save(order: List<HomeSection>): String = order.joinToString(",") { it.id }
    }
}
