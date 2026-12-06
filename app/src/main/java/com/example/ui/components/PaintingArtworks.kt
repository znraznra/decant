package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R

@DrawableRes
fun paintingDrawableRes(paintingId: String): Int = when (paintingId) {
    "mona_lisa" -> R.drawable.painting_mona_lisa
    "pearl_earring" -> R.drawable.painting_pearl_earring
    "birth_of_venus" -> R.drawable.painting_birth_of_venus
    "night_watch" -> R.drawable.painting_night_watch
    "water_lilies" -> R.drawable.painting_water_lilies
    "the_kiss" -> R.drawable.painting_the_kiss
    "mont_sainte_victoire" -> R.drawable.painting_mont_sainte_victoire
    "starry_night" -> R.drawable.painting_starry_night
    "great_wave" -> R.drawable.painting_great_wave
    "red_fuji" -> R.drawable.painting_red_fuji
    "sunflowers" -> R.drawable.painting_sunflowers
    "the_scream" -> R.drawable.painting_the_scream
    else -> R.drawable.painting_starry_night
}

@Composable
fun FamousPaintingImage(
    paintingId: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    Image(
        painter = painterResource(id = paintingDrawableRes(paintingId)),
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
    )
}
