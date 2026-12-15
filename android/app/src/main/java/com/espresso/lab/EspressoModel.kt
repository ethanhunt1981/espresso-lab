package com.espresso.lab

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

internal data class EspressoState(
    var dose: Double = 18.0,
    var grind: Int = 250,
    var temp: Double = 93.0,
    var pressure: Double = 9.0,
    var shotTime: Int = 28,
    var flowRate: Double = 1.5,
    var beverageWeight: Double = 36.0,
    var extractionYield: Double = 20.0,
    var tds: Double = 10.0,
    var channelingIndex: Double = 0.0,
    var acidity: Double = 5.0,
    var sweetness: Double = 8.5,
    var bitterness: Double = 4.5,
    var balancePosition: Double = 50.0
) {
    fun calculate() {
        val grindNorm = (grind / 250.0).pow(2.25)
        val pressureFactor = (pressure / 9.0) * (1.0 - 0.032 * max(0.0, pressure - 8.5))

        channelingIndex = when {
            pressure > 9.5 && grind < 235 ->
                min(1.0, ((pressure - 9.0) * (245 - grind)) / 140.0)
            pressure >= 11.0 -> min(0.8, (pressure - 10.0) * 0.25)
            else -> 0.0
        }

        val tempViscosityFactor = 1.0 + (temp - 93.0) * 0.008
        val channelingFlowSpike = 1.0 + channelingIndex * 0.45
        flowRate = (1.50 * grindNorm * pressureFactor * tempViscosityFactor * channelingFlowSpike)
            .coerceIn(0.25, 5.5)

        val effectiveFlowTime = max(4.0, shotTime - 4.0)
        beverageWeight = (flowRate * effectiveFlowTime).coerceIn(8.0, 110.0)

        val surfaceAreaFactor = (250.0 / grind).pow(1.32)
        val solubilityTempFactor = 1.0 + (temp - 93.0) * 0.026
        val pressureExtractFactor = (pressure / 9.0).pow(0.28) * (1.0 - channelingIndex * 0.22)
        val timeWaterSaturation = 1.0 - exp(
            -(shotTime / 24.5) * (beverageWeight / 36.0).pow(0.35)
        )
        val rawEy = 20.1 * surfaceAreaFactor * solubilityTempFactor * pressureExtractFactor *
            (timeWaterSaturation / (1.0 - exp(-28.0 / 24.5)))
        extractionYield = rawEy.coerceIn(9.0, 28.5)

        val dissolvedGrams = dose * (extractionYield / 100.0)
        tds = ((dissolvedGrams / beverageWeight) * 100.0).coerceIn(2.5, 18.5)

        var rawAcidity = 9.2 * exp(-max(0.0, extractionYield - 13.5) * 0.085) *
            (1.0 - (temp - 93.0) * 0.025)
        rawAcidity = rawAcidity.coerceIn(1.2, 9.8)

        val distanceFromSweetSpot = extractionYield - 20.1
        var rawSweetness = 9.3 * exp(-((distanceFromSweetSpot / 3.4).pow(2))) *
            (1.0 - channelingIndex * 0.45)
        rawSweetness *= 1.0 - kotlin.math.abs(temp - 92.5) * 0.015
        rawSweetness = rawSweetness.coerceIn(1.0, 9.8)

        var rawBitterness = 1.6 +
            (max(0.0, extractionYield - 14.5) / 5.2).pow(2.35) * 3.1 +
            max(0.0, (temp - 92.0) * 0.35) + channelingIndex * 3.2
        rawBitterness = rawBitterness.coerceIn(1.0, 9.9)

        acidity = rawAcidity
        sweetness = rawSweetness
        bitterness = rawBitterness
        balancePosition = (
            50.0 + (extractionYield - 20.0) * 6.2 + (temp - 93.0) * 1.4 +
                channelingIndex * 14.0
            ).coerceIn(4.0, 96.0)
    }

    fun applyPreset(name: String) {
        when (name) {
            "sour" -> {
                grind = 345
                temp = 88.5
                pressure = 8.5
                shotTime = 20
            }
            "bitter" -> {
                grind = 185
                temp = 96.5
                pressure = 10.5
                shotTime = 38
            }
            "turbo" -> {
                grind = 315
                temp = 94.0
                pressure = 6.0
                shotTime = 17
            }
            "lungo" -> {
                grind = 275
                temp = 93.5
                pressure = 9.0
                shotTime = 34
            }
            else -> {
                grind = 250
                temp = 93.0
                pressure = 9.0
                shotTime = 28
            }
        }
        calculate()
    }

    fun applyProfile(profile: CoffeeProfile) {
        grind = profile.grindMicrons.coerceIn(150, 400)
        temp = profile.tempC.coerceIn(86.0, 98.0)
        pressure = profile.pressureBar.coerceIn(3.0, 12.0)
        shotTime = profile.shotTimeS.coerceIn(15, 45)
        dose = profile.dose.coerceIn(5.0, 30.0)
        calculate()
    }
}
