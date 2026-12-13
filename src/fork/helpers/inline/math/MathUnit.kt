// xgram: math unit descriptor, ported from exteraGram (GPLv3)
package com.xgram.helpers.inline.math

enum class UnitKind { CURRENCY, LENGTH, MASS, VOLUME, AREA, TEMPERATURE, SPEED, DURATION }

class MathUnit(
    val code: String,
    val label: String,
    val kind: UnitKind = UnitKind.CURRENCY,
    val scale: Double = 1.0,
    val offset: Double = 0.0,
    val russianLabel: String = label
) {
    fun label(russian: Boolean): String = if (russian) russianLabel else label

    fun toBase(value: Double): Double = value * scale + offset

    fun fromBase(value: Double): Double = (value - offset) / scale
}
