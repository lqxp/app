/*
 * Copyright 2021 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Ported to Kotlin from material-color-utilities 0.4.0 (TypeScript)
 */
package com.getqxchat.ui.theme.mcu

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A colour as hue (0..360), chroma (0..~150) and tone (L*, 0..100). */
class Hct private constructor(private val argb: Int) {
    val hue: Double
    val chroma: Double
    val tone: Double

    init {
        val cam = Cam16.fromInt(argb)
        hue = cam.hue
        chroma = cam.chroma
        tone = lstarFromArgb(argb)
    }

    fun toInt(): Int = argb

    companion object {
        fun from(hue: Double, chroma: Double, tone: Double): Hct = Hct(HctSolver.solveToInt(hue, chroma, tone))
        fun fromInt(argb: Int): Hct = Hct(argb)
    }
}

internal fun isYellowHue(hue: Double): Boolean = hue >= 105 && hue < 125

// JavaScript's Math.round: ties go toward positive infinity, unlike kotlin.math.round.
internal fun jsRound(x: Double): Double {
    val down = floor(x)
    return if (x - down >= 0.5) down + 1 else down
}

internal fun signum(num: Double): Double = if (num < 0) -1.0 else if (num == 0.0) 0.0 else 1.0

internal fun lerp(start: Double, stop: Double, amount: Double): Double = (1.0 - amount) * start + amount * stop

// Not coerceIn: callers pass min > max on purpose and expect this exact order of checks.
internal fun clampDouble(min: Double, max: Double, input: Double): Double =
    if (input < min) min else if (input > max) max else input

internal fun sanitizeDegreesDouble(degrees: Double): Double {
    val d = degrees % 360.0
    return if (d < 0) d + 360.0 else d
}

internal fun rotationDirection(from: Double, to: Double): Double =
    if (sanitizeDegreesDouble(to - from) <= 180.0) 1.0 else -1.0

internal fun differenceDegrees(a: Double, b: Double): Double = 180.0 - abs(abs(a - b) - 180.0)

private fun matrixMultiply(row: DoubleArray, matrix: Array<DoubleArray>): DoubleArray = doubleArrayOf(
    row[0] * matrix[0][0] + row[1] * matrix[0][1] + row[2] * matrix[0][2],
    row[0] * matrix[1][0] + row[1] * matrix[1][1] + row[2] * matrix[1][2],
    row[0] * matrix[2][0] + row[1] * matrix[2][1] + row[2] * matrix[2][2],
)

private val SRGB_TO_XYZ = arrayOf(
    doubleArrayOf(0.41233895, 0.35762064, 0.18051042),
    doubleArrayOf(0.2126, 0.7152, 0.0722),
    doubleArrayOf(0.01932141, 0.11916382, 0.95034478),
)

private val XYZ_TO_SRGB = arrayOf(
    doubleArrayOf(3.2413774792388685, -1.5376652402851851, -0.49885366846268053),
    doubleArrayOf(-0.9691452513005321, 1.8758853451067872, 0.04156585616912061),
    doubleArrayOf(0.05562093689691305, -0.20395524564742123, 1.0571799111220335),
)

private val WHITE_POINT_D65 = doubleArrayOf(95.047, 100.0, 108.883)

internal fun argbFromRgb(red: Int, green: Int, blue: Int): Int =
    (255 shl 24) or ((red and 255) shl 16) or ((green and 255) shl 8) or (blue and 255)

private fun argbFromLinrgb(linrgb: DoubleArray): Int =
    argbFromRgb(delinearized(linrgb[0]), delinearized(linrgb[1]), delinearized(linrgb[2]))

internal fun redFromArgb(argb: Int): Int = (argb shr 16) and 255
internal fun greenFromArgb(argb: Int): Int = (argb shr 8) and 255
internal fun blueFromArgb(argb: Int): Int = argb and 255

private fun argbFromXyz(x: Double, y: Double, z: Double): Int {
    val m = XYZ_TO_SRGB
    val linearR = m[0][0] * x + m[0][1] * y + m[0][2] * z
    val linearG = m[1][0] * x + m[1][1] * y + m[1][2] * z
    val linearB = m[2][0] * x + m[2][1] * y + m[2][2] * z
    return argbFromRgb(delinearized(linearR), delinearized(linearG), delinearized(linearB))
}

private fun xyzFromArgb(argb: Int): DoubleArray = matrixMultiply(
    doubleArrayOf(linearized(redFromArgb(argb)), linearized(greenFromArgb(argb)), linearized(blueFromArgb(argb))),
    SRGB_TO_XYZ,
)

private fun argbFromLstar(lstar: Double): Int {
    val component = delinearized(yFromLstar(lstar))
    return argbFromRgb(component, component, component)
}

internal fun lstarFromArgb(argb: Int): Double = 116.0 * labF(xyzFromArgb(argb)[1] / 100.0) - 16.0

/** Relative luminance Y, 0..100. */
internal fun yFromArgb(argb: Int): Double = xyzFromArgb(argb)[1]

internal fun yFromLstar(lstar: Double): Double = 100.0 * labInvf((lstar + 16.0) / 116.0)

internal fun lstarFromY(y: Double): Double = labF(y / 100.0) * 116.0 - 16.0

private fun linearized(rgbComponent: Int): Double {
    val normalized = rgbComponent / 255.0
    return if (normalized <= 0.040449936) normalized / 12.92 * 100.0
    else ((normalized + 0.055) / 1.055).pow(2.4) * 100.0
}

private fun delinearized(rgbComponent: Double): Int {
    val normalized = rgbComponent / 100.0
    val delinearized = if (normalized <= 0.0031308) normalized * 12.92
    else 1.055 * normalized.pow(1.0 / 2.4) - 0.055
    return jsRound(delinearized * 255.0).coerceIn(0.0, 255.0).toInt()
}

private fun labF(t: Double): Double {
    val e = 216.0 / 24389.0
    val kappa = 24389.0 / 27.0
    return if (t > e) t.pow(1.0 / 3.0) else (kappa * t + 16) / 116
}

private fun labInvf(ft: Double): Double {
    val e = 216.0 / 24389.0
    val kappa = 24389.0 / 27.0
    val ft3 = ft * ft * ft
    return if (ft3 > e) ft3 else (116 * ft - 16) / kappa
}

/** ViewingConditions.DEFAULT: D65, adapting luminance from L* 50, average surround. */
private object ViewingConditions {
    val n: Double
    val aw: Double
    val nbb: Double
    val ncb: Double
    val c: Double
    val nc: Double
    val rgbD: DoubleArray
    val fl: Double
    val fLRoot: Double
    val z: Double

    init {
        val xyz = WHITE_POINT_D65
        val adaptingLuminance = (200.0 / PI) * yFromLstar(50.0) / 100.0
        val backgroundLstar = 50.0
        val surround = 2.0
        val rW = xyz[0] * 0.401288 + xyz[1] * 0.650173 + xyz[2] * -0.051461
        val gW = xyz[0] * -0.250268 + xyz[1] * 1.204414 + xyz[2] * 0.045854
        val bW = xyz[0] * -0.002079 + xyz[1] * 0.048952 + xyz[2] * 0.953127
        val f = 0.8 + surround / 10.0
        c = if (f >= 0.9) lerp(0.59, 0.69, (f - 0.9) * 10.0) else lerp(0.525, 0.59, (f - 0.8) * 10.0)
        var d = f * (1.0 - (1.0 / 3.6) * exp((-adaptingLuminance - 42.0) / 92.0))
        d = if (d > 1.0) 1.0 else if (d < 0.0) 0.0 else d
        nc = f
        rgbD = doubleArrayOf(
            d * (100.0 / rW) + 1.0 - d,
            d * (100.0 / gW) + 1.0 - d,
            d * (100.0 / bW) + 1.0 - d,
        )
        val k = 1.0 / (5.0 * adaptingLuminance + 1.0)
        val k4 = k * k * k * k
        val k4F = 1.0 - k4
        fl = k4 * adaptingLuminance + 0.1 * k4F * k4F * cbrt(5.0 * adaptingLuminance)
        n = yFromLstar(backgroundLstar) / xyz[1]
        z = 1.48 + sqrt(n)
        nbb = 0.725 / n.pow(0.2)
        ncb = nbb
        val rgbAFactors = doubleArrayOf(
            (fl * rgbD[0] * rW / 100.0).pow(0.42),
            (fl * rgbD[1] * gW / 100.0).pow(0.42),
            (fl * rgbD[2] * bW / 100.0).pow(0.42),
        )
        val rgbA = DoubleArray(3) { (400.0 * rgbAFactors[it]) / (rgbAFactors[it] + 27.13) }
        aw = (2.0 * rgbA[0] + rgbA[1] + 0.05 * rgbA[2]) * nbb
        fLRoot = fl.pow(0.25)
    }
}

/** The hue and chroma of CAM16 under the default viewing conditions; the rest of CAM16 is not needed. */
private class Cam16(val hue: Double, val chroma: Double) {
    companion object {
        fun fromInt(argb: Int): Cam16 {
            val vc = ViewingConditions
            val redL = linearized((argb and 0x00ff0000) shr 16)
            val greenL = linearized((argb and 0x0000ff00) shr 8)
            val blueL = linearized(argb and 0x000000ff)
            val x = 0.41233895 * redL + 0.35762064 * greenL + 0.18051042 * blueL
            val y = 0.2126 * redL + 0.7152 * greenL + 0.0722 * blueL
            val z = 0.01932141 * redL + 0.11916382 * greenL + 0.95034478 * blueL
            val rC = 0.401288 * x + 0.650173 * y - 0.051461 * z
            val gC = -0.250268 * x + 1.204414 * y + 0.045854 * z
            val bC = -0.002079 * x + 0.048952 * y + 0.953127 * z
            val rD = vc.rgbD[0] * rC
            val gD = vc.rgbD[1] * gC
            val bD = vc.rgbD[2] * bC
            val rAF = ((vc.fl * abs(rD)) / 100.0).pow(0.42)
            val gAF = ((vc.fl * abs(gD)) / 100.0).pow(0.42)
            val bAF = ((vc.fl * abs(bD)) / 100.0).pow(0.42)
            val rA = (signum(rD) * 400.0 * rAF) / (rAF + 27.13)
            val gA = (signum(gD) * 400.0 * gAF) / (gAF + 27.13)
            val bA = (signum(bD) * 400.0 * bAF) / (bAF + 27.13)
            val a = (11.0 * rA + -12.0 * gA + bA) / 11.0
            val b = (rA + gA - 2.0 * bA) / 9.0
            val u = (20.0 * rA + 20.0 * gA + 21.0 * bA) / 20.0
            val p2 = (40.0 * rA + 20.0 * gA + bA) / 20.0
            val atanDegrees = (atan2(b, a) * 180.0) / PI
            val hue = sanitizeDegreesDouble(atanDegrees)
            val ac = p2 * vc.nbb
            val j = 100.0 * (ac / vc.aw).pow(vc.c * vc.z)
            val huePrime = if (hue < 20.14) hue + 360 else hue
            val eHue = 0.25 * (cos((huePrime * PI) / 180.0 + 2.0) + 3.8)
            val p1 = (50000.0 / 13.0) * eHue * vc.nc * vc.ncb
            val t = (p1 * sqrt(a * a + b * b)) / (u + 0.305)
            val alpha = t.pow(0.9) * (1.64 - 0.29.pow(vc.n)).pow(0.73)
            return Cam16(hue, alpha * sqrt(j / 100.0))
        }
    }
}

private object HctSolver {
    val SCALED_DISCOUNT_FROM_LINRGB = arrayOf(
        doubleArrayOf(0.001200833568784504, 0.002389694492170889, 0.0002795742885861124),
        doubleArrayOf(0.0005891086651375999, 0.0029785502573438758, 0.0003270666104008398),
        doubleArrayOf(0.00010146692491640572, 0.0005364214359186694, 0.0032979401770712076),
    )
    val LINRGB_FROM_SCALED_DISCOUNT = arrayOf(
        doubleArrayOf(1373.2198709594231, -1100.4251190754821, -7.278681089101213),
        doubleArrayOf(-271.815969077903, 559.6580465940733, -32.46047482791194),
        doubleArrayOf(1.9622899599665666, -57.173814538844006, 308.7233197812385),
    )
    val Y_FROM_LINRGB = doubleArrayOf(0.2126, 0.7152, 0.0722)
    val CRITICAL_PLANES = doubleArrayOf(
        0.015176349177441876, 0.045529047532325624, 0.07588174588720938,
        0.10623444424209313, 0.13658714259697685, 0.16693984095186062,
        0.19729253930674434, 0.2276452376616281, 0.2579979360165119,
        0.28835063437139563, 0.3188300904430532, 0.350925934958123,
        0.3848314933096426, 0.42057480301049466, 0.458183274052838,
        0.4976837250274023, 0.5391024159806381, 0.5824650784040898,
        0.6277969426914107, 0.6751227633498623, 0.7244668422128921,
        0.775853049866786, 0.829304845476233, 0.8848452951698498,
        0.942497089126609, 1.0022825574869039, 1.0642236851973577,
        1.1283421258858297, 1.1946592148522128, 1.2631959812511864,
        1.3339731595349034, 1.407011200216447, 1.4823302800086415,
        1.5599503113873272, 1.6398909516233677, 1.7221716113234105,
        1.8068114625156377, 1.8938294463134073, 1.9832442801866852,
        2.075074464868551, 2.1693382909216234, 2.2660538449872063,
        2.36523901573795, 2.4669114995532007, 2.5710888059345764,
        2.6777882626779785, 2.7870270208169257, 2.898822059350997,
        3.0131901897720907, 3.1301480604002863, 3.2497121605402226,
        3.3718988244681087, 3.4967242352587946, 3.624204428461639,
        3.754355295633311, 3.887192587735158, 4.022731918402185,
        4.160988767090289, 4.301978482107941, 4.445716283538092,
        4.592217266055746, 4.741496401646282, 4.893568542229298,
        5.048448422192488, 5.20615066083972, 5.3666897647573375,
        5.5300801301023865, 5.696336044816294, 5.865471690767354,
        6.037501145825082, 6.212438385869475, 6.390297286737924,
        6.571091626112461, 6.7548350853498045, 6.941541251256611,
        7.131223617812143, 7.323895587840543, 7.5195704746346665,
        7.7182615035334345, 7.919981813454504, 8.124744458384042,
        8.332562408825165, 8.543448553206703, 8.757415699253682,
        8.974476575321063, 9.194643831691977, 9.417930041841839,
        9.644347703669503, 9.873909240696694, 10.106627003236781,
        10.342513269534024, 10.58158024687427, 10.8238400726681,
        11.069304815507364, 11.317986476196008, 11.569896988756009,
        11.825048221409341, 12.083451977536606, 12.345119996613247,
        12.610063955123938, 12.878295467455942, 13.149826086772048,
        13.42466730586372, 13.702830557985108, 13.984327217668513,
        14.269168601521828, 14.55736596900856, 14.848930523210871,
        15.143873411576273, 15.44220572664832, 15.743938506781891,
        16.04908273684337, 16.35764934889634, 16.66964922287304,
        16.985093187232053, 17.30399201960269, 17.62635644741625,
        17.95219714852476, 18.281524751807332, 18.614349837764564,
        18.95068293910138, 19.290534541298456, 19.633915083172692,
        19.98083495742689, 20.331304511189067, 20.685334046541502,
        21.042933821039977, 21.404114048223256, 21.76888489811322,
        22.137256497705877, 22.50923893145328, 22.884842241736916,
        23.264076429332462, 23.6469514538663, 24.033477234264016,
        24.42366364919083, 24.817520537484558, 25.21505769858089,
        25.61628489293138, 26.021211842414342, 26.429848230738664,
        26.842203703840827, 27.258287870275353, 27.678110301598522,
        28.10168053274597, 28.529008062403893, 28.96010235337422,
        29.39497283293396, 29.83362889318845, 30.276079891419332,
        30.722335150426627, 31.172403958865512, 31.62629557157785,
        32.08401920991837, 32.54558406207592, 33.010999283389665,
        33.4802739966603, 33.953417292456834, 34.430438229418264,
        34.911345834551085, 35.39614910352207, 35.88485700094671,
        36.37747846067349, 36.87402238606382, 37.37449765026789,
        37.87891309649659, 38.38727753828926, 38.89959975977785,
        39.41588851594697, 39.93615253289054, 40.460400508064545,
        40.98864111053629, 41.520882981230194, 42.05713473317016,
        42.597404951718396, 43.141702194811224, 43.6900349931913,
        44.24241185063697, 44.798841244188324, 45.35933162437017,
        45.92389141541209, 46.49252901546552, 47.065252796817916,
        47.64207110610409, 48.22299226451468, 48.808024568002054,
        49.3971762874833, 49.9904556690408, 50.587870934119984,
        51.189430279724725, 51.79514187861014, 52.40501387947288,
        53.0190544071392, 53.637271562750364, 54.259673423945976,
        54.88626804504493, 55.517063457223934, 56.15206766869424,
        56.79128866487574, 57.43473440856916, 58.08241284012621,
        58.734331877617365, 59.39049941699807, 60.05092333227251,
        60.715611475655585, 61.38457167773311, 62.057811747619894,
        62.7353394731159, 63.417162620860914, 64.10328893648692,
        64.79372614476921, 65.48848194977529, 66.18756403501224,
        66.89098006357258, 67.59873767827808, 68.31084450182222,
        69.02730813691093, 69.74813616640164, 70.47333615344107,
        71.20291564160104, 71.93688215501312, 72.67524319850172,
        73.41800625771542, 74.16517879925733, 74.9167682708136,
        75.67278210128072, 76.43322770089146, 77.1981124613393,
        77.96744375590167, 78.74122893956174, 79.51947534912904,
        80.30219030335869, 81.08938110306934, 81.88105503125999,
        82.67721935322541, 83.4778813166706, 84.28304815182372,
        85.09272707154808, 85.90692527145302, 86.72564993000343,
        87.54890820862819, 88.3767072518277, 89.2090541872801,
        90.04595612594655, 90.88742016217518, 91.73345337380438,
        92.58406282226491, 93.43925555268066, 94.29903859396902,
        95.16341895893969, 96.03240364439274, 96.9059996312159,
        97.78421388448044, 98.6670533535366, 99.55452497210776,
    )

    private val NONE = doubleArrayOf(-1.0, -1.0, -1.0)

    fun sanitizeRadians(angle: Double): Double = (angle + PI * 8) % (PI * 2)

    fun trueDelinearized(rgbComponent: Double): Double {
        val normalized = rgbComponent / 100.0
        val delinearized = if (normalized <= 0.0031308) normalized * 12.92
        else 1.055 * normalized.pow(1.0 / 2.4) - 0.055
        return delinearized * 255.0
    }

    fun chromaticAdaptation(component: Double): Double {
        val af = abs(component).pow(0.42)
        return signum(component) * 400.0 * af / (af + 27.13)
    }

    fun hueOf(linrgb: DoubleArray): Double {
        val scaledDiscount = matrixMultiply(linrgb, SCALED_DISCOUNT_FROM_LINRGB)
        val rA = chromaticAdaptation(scaledDiscount[0])
        val gA = chromaticAdaptation(scaledDiscount[1])
        val bA = chromaticAdaptation(scaledDiscount[2])
        val a = (11.0 * rA + -12.0 * gA + bA) / 11.0
        val b = (rA + gA - 2.0 * bA) / 9.0
        return atan2(b, a)
    }

    fun areInCyclicOrder(a: Double, b: Double, c: Double): Boolean =
        sanitizeRadians(b - a) < sanitizeRadians(c - a)

    fun setCoordinate(source: DoubleArray, coordinate: Double, target: DoubleArray, axis: Int): DoubleArray {
        val t = (coordinate - source[axis]) / (target[axis] - source[axis])
        return DoubleArray(3) { source[it] + (target[it] - source[it]) * t }
    }

    fun isBounded(x: Double): Boolean = 0.0 <= x && x <= 100.0

    fun nthVertex(y: Double, n: Int): DoubleArray {
        val kR = Y_FROM_LINRGB[0]
        val kG = Y_FROM_LINRGB[1]
        val kB = Y_FROM_LINRGB[2]
        val coordA = if (n % 4 <= 1) 0.0 else 100.0
        val coordB = if (n % 2 == 0) 0.0 else 100.0
        return if (n < 4) {
            val g = coordA
            val b = coordB
            val r = (y - g * kG - b * kB) / kR
            if (isBounded(r)) doubleArrayOf(r, g, b) else NONE
        } else if (n < 8) {
            val b = coordA
            val r = coordB
            val g = (y - r * kR - b * kB) / kG
            if (isBounded(g)) doubleArrayOf(r, g, b) else NONE
        } else {
            val r = coordA
            val g = coordB
            val b = (y - r * kR - g * kG) / kB
            if (isBounded(b)) doubleArrayOf(r, g, b) else NONE
        }
    }

    fun bisectToSegment(y: Double, targetHue: Double): Array<DoubleArray> {
        var left = NONE
        var right = left
        var leftHue = 0.0
        var rightHue = 0.0
        var initialized = false
        var uncut = true
        for (n in 0 until 12) {
            val mid = nthVertex(y, n)
            if (mid[0] < 0) continue
            val midHue = hueOf(mid)
            if (!initialized) {
                left = mid
                right = mid
                leftHue = midHue
                rightHue = midHue
                initialized = true
                continue
            }
            if (uncut || areInCyclicOrder(leftHue, midHue, rightHue)) {
                uncut = false
                if (areInCyclicOrder(leftHue, targetHue, midHue)) {
                    right = mid
                    rightHue = midHue
                } else {
                    left = mid
                    leftHue = midHue
                }
            }
        }
        return arrayOf(left, right)
    }

    fun criticalPlaneBelow(x: Double): Int = floor(x - 0.5).toInt()

    fun criticalPlaneAbove(x: Double): Int = ceil(x - 0.5).toInt()

    fun bisectToLimit(y: Double, targetHue: Double): DoubleArray {
        val segment = bisectToSegment(y, targetHue)
        var left = segment[0]
        var leftHue = hueOf(left)
        var right = segment[1]
        for (axis in 0 until 3) {
            if (left[axis] != right[axis]) {
                var lPlane: Int
                var rPlane: Int
                if (left[axis] < right[axis]) {
                    lPlane = criticalPlaneBelow(trueDelinearized(left[axis]))
                    rPlane = criticalPlaneAbove(trueDelinearized(right[axis]))
                } else {
                    lPlane = criticalPlaneAbove(trueDelinearized(left[axis]))
                    rPlane = criticalPlaneBelow(trueDelinearized(right[axis]))
                }
                for (i in 0 until 8) {
                    if (abs(rPlane - lPlane) <= 1) break
                    val mPlane = floor((lPlane + rPlane) / 2.0).toInt()
                    val mid = setCoordinate(left, CRITICAL_PLANES[mPlane], right, axis)
                    val midHue = hueOf(mid)
                    if (areInCyclicOrder(leftHue, targetHue, midHue)) {
                        right = mid
                        rPlane = mPlane
                    } else {
                        left = mid
                        leftHue = midHue
                        lPlane = mPlane
                    }
                }
            }
        }
        return DoubleArray(3) { (left[it] + right[it]) / 2 }
    }

    fun inverseChromaticAdaptation(adapted: Double): Double {
        val adaptedAbs = abs(adapted)
        val base = maxOf(0.0, 27.13 * adaptedAbs / (400.0 - adaptedAbs))
        return signum(adapted) * base.pow(1.0 / 0.42)
    }

    fun findResultByJ(hueRadians: Double, chroma: Double, y: Double): Int {
        var j = sqrt(y) * 11.0
        val vc = ViewingConditions
        val tInnerCoeff = 1 / (1.64 - 0.29.pow(vc.n)).pow(0.73)
        val eHue = 0.25 * (cos(hueRadians + 2.0) + 3.8)
        val p1 = eHue * (50000.0 / 13.0) * vc.nc * vc.ncb
        val hSin = sin(hueRadians)
        val hCos = cos(hueRadians)
        for (iterationRound in 0 until 5) {
            val jNormalized = j / 100.0
            val alpha = if (chroma == 0.0 || j == 0.0) 0.0 else chroma / sqrt(jNormalized)
            val t = (alpha * tInnerCoeff).pow(1.0 / 0.9)
            val ac = vc.aw * jNormalized.pow(1.0 / vc.c / vc.z)
            val p2 = ac / vc.nbb
            val gamma = 23.0 * (p2 + 0.305) * t / (23.0 * p1 + 11 * t * hCos + 108.0 * t * hSin)
            val a = gamma * hCos
            val b = gamma * hSin
            val rA = (460.0 * p2 + 451.0 * a + 288.0 * b) / 1403.0
            val gA = (460.0 * p2 - 891.0 * a - 261.0 * b) / 1403.0
            val bA = (460.0 * p2 - 220.0 * a - 6300.0 * b) / 1403.0
            val linrgb = matrixMultiply(
                doubleArrayOf(inverseChromaticAdaptation(rA), inverseChromaticAdaptation(gA), inverseChromaticAdaptation(bA)),
                LINRGB_FROM_SCALED_DISCOUNT,
            )
            if (linrgb[0] < 0 || linrgb[1] < 0 || linrgb[2] < 0) return 0
            val fnj = Y_FROM_LINRGB[0] * linrgb[0] + Y_FROM_LINRGB[1] * linrgb[1] + Y_FROM_LINRGB[2] * linrgb[2]
            if (fnj <= 0) return 0
            if (iterationRound == 4 || abs(fnj - y) < 0.002) {
                if (linrgb[0] > 100.01 || linrgb[1] > 100.01 || linrgb[2] > 100.01) return 0
                return argbFromLinrgb(linrgb)
            }
            j = j - (fnj - y) * j / (2 * fnj)
        }
        return 0
    }

    fun solveToInt(hueDegrees: Double, chroma: Double, lstar: Double): Int {
        if (chroma < 0.0001 || lstar < 0.0001 || lstar > 99.9999) return argbFromLstar(lstar)
        val hueRadians = sanitizeDegreesDouble(hueDegrees) / 180 * PI
        val y = yFromLstar(lstar)
        val exactAnswer = findResultByJ(hueRadians, chroma, y)
        // 0 is the JS sentinel for "no exact answer"; opaque ARGB is never 0.
        if (exactAnswer != 0) return exactAnswer
        return argbFromLinrgb(bisectToLimit(y, hueRadians))
    }
}
