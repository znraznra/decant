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

    val allPaintings: List<PaintingSpec> = listOf(
        // Masters (Renaissance & Dutch)
        PaintingSpec(
            id = "mona_lisa",
            title = "Mona Lisa",
            artist = "Leonardo da Vinci",
            year = "c. 1503",
            origin = "Italy",
            gallery = PaintingGallery.MASTERS,
            aspectRatio = 604f / 900f,
            cols = 3,
            rows = 4
        ),
        PaintingSpec(
            id = "pearl_earring",
            title = "Girl with a Pearl Earring",
            artist = "Johannes Vermeer",
            year = "c. 1665",
            origin = "Netherlands",
            gallery = PaintingGallery.MASTERS,
            aspectRatio = 760f / 900f,
            cols = 3,
            rows = 4
        ),
        PaintingSpec(
            id = "birth_of_venus",
            title = "The Birth of Venus",
            artist = "Sandro Botticelli",
            year = "c. 1485",
            origin = "Italy",
            gallery = PaintingGallery.MASTERS,
            aspectRatio = 900f / 565f,
            cols = 4,
            rows = 3
        ),
        PaintingSpec(
            id = "night_watch",
            title = "The Night Watch",
            artist = "Rembrandt van Rijn",
            year = "1642",
            origin = "Netherlands",
            gallery = PaintingGallery.MASTERS,
            aspectRatio = 900f / 754f,
            cols = 4,
            rows = 3
        ),

        // Impressionism & Modern Colorists
        PaintingSpec(
            id = "water_lilies",
            title = "Water Lilies",
            artist = "Claude Monet",
            year = "1906",
            origin = "France",
            gallery = PaintingGallery.IMPRESSIONISM,
            aspectRatio = 900f / 864f,
            cols = 4,
            rows = 3
        ),
        PaintingSpec(
            id = "the_kiss",
            title = "The Kiss",
            artist = "Gustav Klimt",
            year = "1908",
            origin = "Austria",
            gallery = PaintingGallery.IMPRESSIONISM,
            aspectRatio = 897f / 900f,
            cols = 3,
            rows = 4
        ),
        PaintingSpec(
            id = "mont_sainte_victoire",
            title = "Mont Sainte-Victoire",
            artist = "Paul Cézanne",
            year = "1904",
            origin = "France",
            gallery = PaintingGallery.IMPRESSIONISM,
            aspectRatio = 900f / 714f,
            cols = 4,
            rows = 3
        ),
        PaintingSpec(
            id = "starry_night",
            title = "The Starry Night",
            artist = "Vincent van Gogh",
            year = "1889",
            origin = "France",
            gallery = PaintingGallery.IMPRESSIONISM,
            aspectRatio = 900f / 713f,
            cols = 4,
            rows = 3
        ),

        // World Art (Ukiyo-e & Expressions)
        PaintingSpec(
            id = "great_wave",
            title = "The Great Wave off Kanagawa",
            artist = "Katsushika Hokusai",
            year = "1831",
            origin = "Japan",
            gallery = PaintingGallery.WORLD_ART,
            aspectRatio = 900f / 605f,
            cols = 4,
            rows = 3
        ),
        PaintingSpec(
            id = "red_fuji",
            title = "Fine Wind, Clear Morning",
            artist = "Katsushika Hokusai",
            year = "c. 1830",
            origin = "Japan",
            gallery = PaintingGallery.WORLD_ART,
            aspectRatio = 900f / 601f,
            cols = 4,
            rows = 3
        ),
        PaintingSpec(
            id = "sunflowers",
            title = "Sunflowers",
            artist = "Vincent van Gogh",
            year = "1888",
            origin = "France",
            gallery = PaintingGallery.WORLD_ART,
            aspectRatio = 713f / 900f,
            cols = 3,
            rows = 4
        ),
        PaintingSpec(
            id = "the_scream",
            title = "The Scream",
            artist = "Edvard Munch",
            year = "1893",
            origin = "Norway",
            gallery = PaintingGallery.WORLD_ART,
            aspectRatio = 725f / 900f,
            cols = 3,
            rows = 4
        )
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
