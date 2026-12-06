package com.example.domain

enum class PaintingGallery(val title: String, val subtitle: String) {
    MASTERS("Masters", "Renaissance & Dutch"),
    IMPRESSIONISM("Colorists", "Impressionism & Modern"),
    WORLD_ART("World Art", "Ukiyo-e & Expressions")
}

data class PaintingSpec(
    val id: String,
    val title: String,
    val artist: String,
    val year: String,
    val origin: String,
    val gallery: PaintingGallery,
    val aspectRatio: Float = 0.75f,
    val cols: Int = PAINTING_GRID_COLS,
    val rows: Int = PAINTING_GRID_ROWS
) {
    val pieceCount: Int get() = cols * rows
}

object CollectiblePaintings {

    private fun painting(
        id: String,
        title: String,
        artist: String,
        year: String,
        origin: String,
        gallery: PaintingGallery,
        widthPx: Int,
        heightPx: Int
    ): PaintingSpec = PaintingSpec(
        id = id,
        title = title,
        artist = artist,
        year = year,
        origin = origin,
        gallery = gallery,
        aspectRatio = widthPx.toFloat() / heightPx.toFloat(),
        cols = if (widthPx > heightPx) 4 else 3,
        rows = if (widthPx > heightPx) 3 else 4
    )

    val allPaintings: List<PaintingSpec> = listOf(
        // Masters (17: Renaissance, Dutch & Romantic)
        painting("mona_lisa", "Mona Lisa", "Leonardo da Vinci", "c. 1503", "Italy", PaintingGallery.MASTERS, 604, 900),
        painting("pearl_earring", "Girl with a Pearl Earring", "Johannes Vermeer", "c. 1665", "Netherlands", PaintingGallery.MASTERS, 760, 900),
        painting("birth_of_venus", "The Birth of Venus", "Sandro Botticelli", "c. 1485", "Italy", PaintingGallery.MASTERS, 900, 565),
        painting("night_watch", "The Night Watch", "Rembrandt van Rijn", "1642", "Netherlands", PaintingGallery.MASTERS, 900, 754),
        painting("last_supper", "The Last Supper", "Leonardo da Vinci", "c. 1498", "Italy", PaintingGallery.MASTERS, 760, 399),
        painting("school_of_athens", "The School of Athens", "Raphael", "1511", "Italy", PaintingGallery.MASTERS, 760, 590),
        painting("creation_of_adam", "The Creation of Adam", "Michelangelo", "c. 1512", "Italy", PaintingGallery.MASTERS, 760, 338),
        painting("arnolfini_portrait", "The Arnolfini Portrait", "Jan van Eyck", "1434", "Netherlands", PaintingGallery.MASTERS, 556, 760),
        painting("earthly_delights", "The Garden of Earthly Delights", "Hieronymus Bosch", "c. 1510", "Netherlands", PaintingGallery.MASTERS, 760, 432),
        painting("the_milkmaid", "The Milkmaid", "Johannes Vermeer", "c. 1658", "Netherlands", PaintingGallery.MASTERS, 678, 760),
        painting("las_meninas", "Las Meninas", "Diego Velázquez", "1656", "Spain", PaintingGallery.MASTERS, 660, 760),
        painting("wanderer_sea_fog", "Wanderer above the Sea of Fog", "Caspar David Friedrich", "1818", "Germany", PaintingGallery.MASTERS, 594, 760),
        painting("liberty_leading", "Liberty Leading the People", "Eugène Delacroix", "1830", "France", PaintingGallery.MASTERS, 760, 602),
        painting("the_swing", "The Swing", "Jean-Honoré Fragonard", "1767", "France", PaintingGallery.MASTERS, 595, 760),
        painting("fighting_temeraire", "The Fighting Temeraire", "J. M. W. Turner", "1839", "United Kingdom", PaintingGallery.MASTERS, 760, 564),
        painting("napoleon_alps", "Napoleon Crossing the Alps", "Jacques-Louis David", "1801", "France", PaintingGallery.MASTERS, 648, 760),
        painting("third_of_may", "The Third of May 1808", "Francisco Goya", "1814", "Spain", PaintingGallery.MASTERS, 760, 587),

        // Colorists (17: Impressionism & Modern)
        painting("water_lilies", "Water Lilies", "Claude Monet", "1906", "France", PaintingGallery.IMPRESSIONISM, 900, 864),
        painting("the_kiss", "The Kiss", "Gustav Klimt", "1908", "Austria", PaintingGallery.IMPRESSIONISM, 897, 900),
        painting("mont_sainte_victoire", "Mont Sainte-Victoire", "Paul Cézanne", "1904", "France", PaintingGallery.IMPRESSIONISM, 900, 714),
        painting("starry_night", "The Starry Night", "Vincent van Gogh", "1889", "France", PaintingGallery.IMPRESSIONISM, 900, 713),
        painting("impression_sunrise", "Impression, Sunrise", "Claude Monet", "1872", "France", PaintingGallery.IMPRESSIONISM, 760, 590),
        painting("woman_parasol", "Woman with a Parasol", "Claude Monet", "1875", "France", PaintingGallery.IMPRESSIONISM, 612, 760),
        painting("moulin_galette", "Bal du moulin de la Galette", "Pierre-Auguste Renoir", "1876", "France", PaintingGallery.IMPRESSIONISM, 760, 565),
        painting("dance_class", "The Dance Class", "Edgar Degas", "1874", "France", PaintingGallery.IMPRESSIONISM, 681, 760),
        painting("grande_jatte", "A Sunday on La Grande Jatte", "Georges Seurat", "1884", "France", PaintingGallery.IMPRESSIONISM, 760, 506),
        painting("card_players", "The Card Players", "Paul Cézanne", "c. 1895", "France", PaintingGallery.IMPRESSIONISM, 760, 623),
        painting("cafe_terrace", "Café Terrace at Night", "Vincent van Gogh", "1888", "France", PaintingGallery.IMPRESSIONISM, 594, 760),
        painting("irises", "Irises", "Vincent van Gogh", "1889", "France", PaintingGallery.IMPRESSIONISM, 760, 587),
        painting("bedroom_arles", "Bedroom in Arles", "Vincent van Gogh", "1888", "France", PaintingGallery.IMPRESSIONISM, 760, 595),
        painting("adele_bloch_bauer", "Portrait of Adele Bloch-Bauer I", "Gustav Klimt", "1907", "Austria", PaintingGallery.IMPRESSIONISM, 760, 760),
        painting("water_lily_pond", "The Water-Lily Pond", "Claude Monet", "1899", "France", PaintingGallery.IMPRESSIONISM, 608, 760),
        painting("composition_viii", "Composition 8", "Wassily Kandinsky", "1923", "Germany", PaintingGallery.IMPRESSIONISM, 760, 553),
        painting("sleeping_gypsy", "The Sleeping Gypsy", "Henri Rousseau", "1897", "France", PaintingGallery.IMPRESSIONISM, 760, 485),

        // World Art (16: Ukiyo-e & Expressions)
        painting("great_wave", "The Great Wave off Kanagawa", "Katsushika Hokusai", "1831", "Japan", PaintingGallery.WORLD_ART, 900, 605),
        painting("red_fuji", "Fine Wind, Clear Morning", "Katsushika Hokusai", "c. 1830", "Japan", PaintingGallery.WORLD_ART, 900, 601),
        painting("sunflowers", "Sunflowers", "Vincent van Gogh", "1888", "France", PaintingGallery.WORLD_ART, 713, 900),
        painting("the_scream", "The Scream", "Edvard Munch", "1893", "Norway", PaintingGallery.WORLD_ART, 725, 900),
        painting("shin_ohashi", "Sudden Shower over Shin-Ōhashi Bridge", "Utagawa Hiroshige", "1857", "Japan", PaintingGallery.WORLD_ART, 501, 760),
        painting("plum_estate_kameido", "Plum Estate, Kameido", "Utagawa Hiroshige", "1857", "Japan", PaintingGallery.WORLD_ART, 517, 760),
        painting("wind_thunder_gods", "Wind God and Thunder God", "Tawaraya Sōtatsu", "17th c.", "Japan", PaintingGallery.WORLD_ART, 760, 348),
        painting("ninth_wave", "The Ninth Wave", "Ivan Aivazovsky", "1850", "Russia", PaintingGallery.WORLD_ART, 760, 502),
        painting("flaming_june", "Flaming June", "Frederic Leighton", "1895", "United Kingdom", PaintingGallery.WORLD_ART, 759, 760),
        painting("ophelia", "Ophelia", "John Everett Millais", "1852", "United Kingdom", PaintingGallery.WORLD_ART, 760, 517),
        painting("lady_of_shalott", "The Lady of Shalott", "John William Waterhouse", "1888", "United Kingdom", PaintingGallery.WORLD_ART, 760, 583),
        painting("breezing_up", "Breezing Up (A Fair Wind)", "Winslow Homer", "1876", "United States", PaintingGallery.WORLD_ART, 760, 478),
        painting("gulf_stream", "The Gulf Stream", "Winslow Homer", "1899", "United States", PaintingGallery.WORLD_ART, 760, 457),
        painting("madame_x", "Portrait of Madame X", "John Singer Sargent", "1884", "United States", PaintingGallery.WORLD_ART, 391, 760),
        painting("whistlers_mother", "Whistler's Mother", "James McNeill Whistler", "1871", "United States", PaintingGallery.WORLD_ART, 760, 676),
        painting("girl_with_peaches", "Girl with Peaches", "Valentin Serov", "1887", "Russia", PaintingGallery.WORLD_ART, 676, 760)
    )

    fun paintingsForGallery(gallery: PaintingGallery): List<PaintingSpec> =
        allPaintings.filter { it.gallery == gallery }

    fun findById(id: String): PaintingSpec? =
        allPaintings.firstOrNull { it.id == id }

    fun isPaintingCompleted(painting: PaintingSpec, placedPieces: Map<String, List<Int>>): Boolean {
        val placed = placedPieces[painting.id].orEmpty()
        return placed.distinct().count { it in 0 until painting.pieceCount } >= painting.pieceCount
    }

    /**
     * The first painting in each museum gallery starts unlocked; subsequent paintings
     * unlock sequentially as the preceding painting in that gallery is completed.
     */
    fun isPaintingUnlocked(paintingId: String, placedPieces: Map<String, List<Int>>): Boolean {
        val target = findById(paintingId) ?: return false
        val list = paintingsForGallery(target.gallery)
        val idx = list.indexOfFirst { it.id == paintingId }
        if (idx <= 0) return true
        return isPaintingCompleted(list[idx - 1], placedPieces)
    }

    fun completedPaintingCount(placedPieces: Map<String, List<Int>>): Int =
        allPaintings.count { isPaintingCompleted(it, placedPieces) }

    fun totalPlacedPiecesCount(placedPieces: Map<String, List<Int>>): Int =
        allPaintings.sumOf { spec ->
            placedPieces[spec.id].orEmpty().distinct().count { it in 0 until spec.pieceCount }
        }

    fun totalPossiblePiecesCount(): Int =
        allPaintings.sumOf { it.pieceCount }
}
