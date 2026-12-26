package com.diriabas.liteweather.data

import android.content.Context
import com.diriabas.liteweather.domain.City

class CityStore(context: Context) {
    private val prefs = context.getSharedPreferences("liteweather_city", Context.MODE_PRIVATE)

    fun load(): City? {
        val name = prefs.getString(KEY_NAME, null) ?: return null
        return City(
            name = name,
            country = prefs.getString(KEY_COUNTRY, null),
            latitude = Double.fromBits(prefs.getLong(KEY_LAT, 0L)),
            longitude = Double.fromBits(prefs.getLong(KEY_LON, 0L)),
            region = prefs.getString(KEY_REGION, null),
        )
    }

    fun save(city: City) {
        prefs.edit()
            .putString(KEY_NAME, city.name)
            .putString(KEY_COUNTRY, city.country)
            .putString(KEY_REGION, city.region)
            .putLong(KEY_LAT, city.latitude.toRawBits())
            .putLong(KEY_LON, city.longitude.toRawBits())
            .apply()
    }

    private companion object {
        const val KEY_NAME = "name"
        const val KEY_COUNTRY = "country"
        const val KEY_REGION = "region"
        const val KEY_LAT = "lat"
        const val KEY_LON = "lon"
    }
}
