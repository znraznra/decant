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
    // Masters
    "mona_lisa" -> R.drawable.painting_mona_lisa
    "pearl_earring" -> R.drawable.painting_pearl_earring
    "birth_of_venus" -> R.drawable.painting_birth_of_venus
    "night_watch" -> R.drawable.painting_night_watch
    "last_supper" -> R.drawable.painting_last_supper
    "school_of_athens" -> R.drawable.painting_school_of_athens
    "creation_of_adam" -> R.drawable.painting_creation_of_adam
    "arnolfini_portrait" -> R.drawable.painting_arnolfini_portrait
    "earthly_delights" -> R.drawable.painting_earthly_delights
    "the_milkmaid" -> R.drawable.painting_the_milkmaid
    "las_meninas" -> R.drawable.painting_las_meninas
    "wanderer_sea_fog" -> R.drawable.painting_wanderer_sea_fog
    "liberty_leading" -> R.drawable.painting_liberty_leading
    "the_swing" -> R.drawable.painting_the_swing
    "fighting_temeraire" -> R.drawable.painting_fighting_temeraire
    "napoleon_alps" -> R.drawable.painting_napoleon_alps
    "third_of_may" -> R.drawable.painting_third_of_may

    // Colorists / Impressionism & Modern
    "water_lilies" -> R.drawable.painting_water_lilies
    "the_kiss" -> R.drawable.painting_the_kiss
    "mont_sainte_victoire" -> R.drawable.painting_mont_sainte_victoire
    "starry_night" -> R.drawable.painting_starry_night
    "impression_sunrise" -> R.drawable.painting_impression_sunrise
    "woman_parasol" -> R.drawable.painting_woman_parasol
    "moulin_galette" -> R.drawable.painting_moulin_galette
    "dance_class" -> R.drawable.painting_dance_class
    "grande_jatte" -> R.drawable.painting_grande_jatte
    "card_players" -> R.drawable.painting_card_players
    "cafe_terrace" -> R.drawable.painting_cafe_terrace
    "irises" -> R.drawable.painting_irises
    "bedroom_arles" -> R.drawable.painting_bedroom_arles
    "adele_bloch_bauer" -> R.drawable.painting_adele_bloch_bauer
    "water_lily_pond" -> R.drawable.painting_water_lily_pond
    "composition_viii" -> R.drawable.painting_composition_viii
    "sleeping_gypsy" -> R.drawable.painting_sleeping_gypsy

    // World Art
    "great_wave" -> R.drawable.painting_great_wave
    "red_fuji" -> R.drawable.painting_red_fuji
    "sunflowers" -> R.drawable.painting_sunflowers
    "the_scream" -> R.drawable.painting_the_scream
    "shin_ohashi" -> R.drawable.painting_shin_ohashi
    "plum_estate_kameido" -> R.drawable.painting_plum_estate_kameido
    "wind_thunder_gods" -> R.drawable.painting_wind_thunder_gods
    "ninth_wave" -> R.drawable.painting_ninth_wave
    "flaming_june" -> R.drawable.painting_flaming_june
    "ophelia" -> R.drawable.painting_ophelia
    "lady_of_shalott" -> R.drawable.painting_lady_of_shalott
    "breezing_up" -> R.drawable.painting_breezing_up
    "gulf_stream" -> R.drawable.painting_gulf_stream
    "madame_x" -> R.drawable.painting_madame_x
    "whistlers_mother" -> R.drawable.painting_whistlers_mother
    "girl_with_peaches" -> R.drawable.painting_girl_with_peaches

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
