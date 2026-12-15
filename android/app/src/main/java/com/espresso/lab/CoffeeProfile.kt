package com.espresso.lab

import org.json.JSONObject
import java.time.Instant

internal data class CoffeeProfile(
    val brand: String,
    val coffeeName: String,
    val origin: String = "",
    val roastLevel: String = "mittel",
    val process: String = "",
    val dose: Double = 18.0,
    val grindMicrons: Int = 250,
    val tempC: Double = 93.0,
    val pressureBar: Double = 9.0,
    val shotTimeS: Int = 28,
    val eyPercent: Double? = null,
    val tdsPercent: Double? = null,
    val acidity: Double? = null,
    val sweetness: Double? = null,
    val bitterness: Double? = null,
    val notes: String = "",
    val authorName: String = "",
    val id: String? = null,
    val createdAt: String = Instant.now().toString(),
    val localOnly: Boolean = false,
    val votes: Int = 0
) {
    fun toJson(includeId: Boolean = true): JSONObject = JSONObject().apply {
        if (includeId && id != null) put("id", id)
        put("brand", brand)
        put("coffee_name", coffeeName)
        put("origin", if (origin.isBlank()) JSONObject.NULL else origin)
        put("roast_level", roastLevel)
        put("process", if (process.isBlank()) JSONObject.NULL else process)
        put("dose", dose)
        put("grind_microns", grindMicrons)
        put("temp_c", tempC)
        put("pressure_bar", pressureBar)
        put("shot_time_s", shotTimeS)
        put("ey_percent", eyPercent ?: JSONObject.NULL)
        put("tds_percent", tdsPercent ?: JSONObject.NULL)
        put("acidity", acidity ?: JSONObject.NULL)
        put("sweetness", sweetness ?: JSONObject.NULL)
        put("bitterness", bitterness ?: JSONObject.NULL)
        put("notes", if (notes.isBlank()) JSONObject.NULL else notes)
        put("author_name", if (authorName.isBlank()) JSONObject.NULL else authorName)
        put("created_at", createdAt)
        if (localOnly) put("_local", true)
    }

    companion object {
        private fun JSONObject.text(key: String, fallback: String = ""): String {
            val value = opt(key)
            return if (value == null || value == JSONObject.NULL) fallback else value.toString()
        }

        private fun JSONObject.number(key: String, fallback: Double): Double {
            val value = opt(key)
            if (value == null || value == JSONObject.NULL) return fallback
            return value.toString().toDoubleOrNull() ?: fallback
        }

        private fun JSONObject.optionalNumber(key: String): Double? {
            val value = opt(key)
            if (value == null || value == JSONObject.NULL) return null
            return value.toString().toDoubleOrNull()?.takeIf { it.isFinite() }
        }

        fun fromJson(json: JSONObject, localOnly: Boolean = json.optBoolean("_local", false)): CoffeeProfile =
            CoffeeProfile(
                brand = json.text("brand").take(80),
                coffeeName = json.text("coffee_name", json.text("coffeeName")).take(120),
                origin = json.text("origin").take(120),
                roastLevel = json.text("roast_level", "mittel").takeIf { it in ROAST_LEVELS } ?: "mittel",
                process = json.text("process").take(60),
                dose = json.number("dose", 18.0).coerceIn(5.0, 30.0),
                grindMicrons = json.number("grind_microns", 250.0).toInt().coerceIn(150, 400),
                tempC = json.number("temp_c", 93.0).coerceIn(86.0, 98.0),
                pressureBar = json.number("pressure_bar", 9.0).coerceIn(3.0, 12.0),
                shotTimeS = json.number("shot_time_s", 28.0).toInt().coerceIn(15, 45),
                eyPercent = json.optionalNumber("ey_percent")?.coerceIn(5.0, 35.0),
                tdsPercent = json.optionalNumber("tds_percent")?.coerceIn(1.0, 25.0),
                acidity = json.optionalNumber("acidity")?.coerceIn(0.0, 10.0),
                sweetness = json.optionalNumber("sweetness")?.coerceIn(0.0, 10.0),
                bitterness = json.optionalNumber("bitterness")?.coerceIn(0.0, 10.0),
                notes = json.text("notes").take(500),
                authorName = json.text("author_name").take(40),
                id = json.text("id").takeIf { it.isNotBlank() },
                createdAt = json.text("created_at", Instant.now().toString()),
                localOnly = localOnly,
                votes = json.optInt("_votes", 0)
            )
    }
}

internal val ROAST_LEVELS = listOf("hell", "mittel-hell", "mittel", "mittel-dunkel", "dunkel")
