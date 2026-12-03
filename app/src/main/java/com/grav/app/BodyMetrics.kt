package com.grav.app

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

enum class BiologicalSex(val key: String, val label: String) {
    Male("male", "Male"),
    Female("female", "Female");

    companion object {
        fun fromKey(key: String?): BiologicalSex? = entries.firstOrNull { it.key == key }
    }
}

data class UserProfile(
    val name: String = "",
    val goalKg: Double? = null,
    val heightCm: Double? = null,
    val birthYear: Int? = null,
    val sex: BiologicalSex? = null,
) {
    fun age(today: LocalDate = LocalDate.now()): Int? =
        birthYear?.let { (today.year - it).coerceIn(10, 110) }

    val hasBiaBiometrics: Boolean
        get() = heightCm != null && validHeightCm(heightCm) && birthYear != null && sex != null

    val idealWeightKg: Double?
        get() = heightCm?.takeIf(::validHeightCm)?.let { h ->
            val m = h / 100.0
            21.7 * m * m
        }
}

enum class MetricZone(val label: String) {
    Low("Low"),
    Optimal("Optimal"),
    Elevated("Elevated"),
    High("High"),
}

enum class MetricCategory {
    Weight,
    Fat,
    Muscle,
    Water,
    Metabolism,
    Bone,
    Vitality,
}

enum class MetricId(val title: String, val shortTitle: String, val unit: String, val category: MetricCategory) {
    BodyFat("Body Fat", "Body Fat", "%", MetricCategory.Fat),
    SkeletalMuscle("Skeletal Muscle", "Skeletal Muscle", "kg", MetricCategory.Muscle),
    BodyWater("Body Water", "Body Water", "%", MetricCategory.Water),
    Bmi("BMI", "BMI", "", MetricCategory.Weight),
    VisceralFat("Visceral Fat", "Visceral Fat", "", MetricCategory.Metabolism),
    Bmr("Basal Metabolic Rate", "BMR", "kcal", MetricCategory.Metabolism),
    BoneMass("Bone Mass", "Bone Mass", "kg", MetricCategory.Bone),
    Protein("Protein", "Protein", "%", MetricCategory.Bone),
    LeanMass("Lean Body Mass", "Lean Mass", "kg", MetricCategory.Muscle),
    MetabolicAge("Metabolic Age", "Metabolic Age", "yrs", MetricCategory.Vitality),
    IdealWeight("Ideal Weight", "Ideal Weight", "kg", MetricCategory.Vitality),
    Impedance("BIA Impedance", "Impedance", "Ω", MetricCategory.Weight),
}

data class MetricInsight(
    val id: MetricId,
    val value: Double,
    val formattedValue: String,
    val secondaryText: String,
    val zone: MetricZone,
    val zoneLabel: String,
    val rangeFraction: Float, // 0..1 position along the visual range bar
    val optimalStart: Float,  // 0..1 start of optimal band
    val optimalEnd: Float,    // 0..1 end of optimal band
    val rangeMinLabel: String,
    val rangeMaxLabel: String,
    val optimalRangeText: String,
    val explanation: String,
)

/**
 * Full Xiaomi Mi Body Composition Scale 2 sensor-derived metrics using peer-reviewed BIA equations:
 * - Fat-Free Mass & Body Fat: Sun et al. (2003), Am J Clin Nutr 77:331–340
 * - Total Body Water: Sun et al. (2003), Am J Clin Nutr 77:331–340
 * - Skeletal Muscle Mass: Janssen et al. (2000), J Appl Physiol 89:465–471
 * - Basal Metabolic Rate: Katch-McArdle (FFM-based) vs Mifflin-St Jeor (1990) for Metabolic Age
 */
data class BodyComposition(
    val weightKg: Double,
    val impedanceOhms: Int,
    val bmi: Double,
    val idealWeightKg: Double,
    val bodyFatPct: Double,
    val fatMassKg: Double,
    val fatFreeMassKg: Double,
    val skeletalMuscleKg: Double,
    val skeletalMusclePct: Double,
    val bodyWaterPct: Double,
    val bodyWaterLiters: Double,
    val boneMassKg: Double,
    val proteinPct: Double,
    val visceralFatIndex: Int,
    val bmrKcal: Int,
    val metabolicAge: Int,
    val bodyScore: Int,
    val bodyType: String,
    val insights: Map<MetricId, MetricInsight>,
)

data class BasicBmiMetrics(
    val bmi: Double,
    val idealWeightKg: Double,
    val bmiInsight: MetricInsight,
    val idealWeightInsight: MetricInsight,
)

fun computeBasicBmi(weightKg: Double, profile: UserProfile): BasicBmiMetrics? {
    val h = profile.heightCm?.takeIf(::validHeightCm) ?: return null
    if (!validWeight(weightKg)) return null
    val m = h / 100.0
    val bmi = weightKg / (m * m)
    val ideal = 21.7 * m * m
    return BasicBmiMetrics(
        bmi = bmi,
        idealWeightKg = ideal,
        bmiInsight = buildBmiInsight(bmi, ideal),
        idealWeightInsight = buildIdealWeightInsight(weightKg, ideal),
    )
}

fun computeBodyComposition(
    weightKg: Double,
    impedanceOhms: Int,
    profile: UserProfile,
    today: LocalDate = LocalDate.now(),
): BodyComposition? {
    val heightCm = profile.heightCm?.takeIf(::validHeightCm) ?: return null
    val age = profile.age(today) ?: return null
    val sex = profile.sex ?: return null
    if (!validWeight(weightKg) || !validImpedance(impedanceOhms)) return null

    val isMale = sex == BiologicalSex.Male
    val heightM = heightCm / 100.0
    val bmi = weightKg / (heightM * heightM)
    val idealWeight = 21.7 * heightM * heightM
    val impedanceIndex = (heightCm * heightCm) / impedanceOhms.toDouble()

    // 1. Fat-Free Mass (Sun et al., 2003 multicomponent BIA model)
    val rawFfm = if (isMale) {
        -10.68 + 0.65 * impedanceIndex + 0.26 * weightKg + 0.02 * impedanceOhms
    } else {
        -9.53 + 0.69 * impedanceIndex + 0.17 * weightKg + 0.02 * impedanceOhms
    }
    val ffm = rawFfm.coerceIn(weightKg * 0.42, weightKg * 0.96)
    val fatMass = (weightKg - ffm).coerceAtLeast(weightKg * 0.04)
    val bodyFatPct = ((fatMass / weightKg) * 100.0).coerceIn(4.0, 58.0)

    // 2. Total Body Water (Sun et al., 2003 TBW model)
    val rawTbw = if (isMale) {
        1.20 + 0.45 * impedanceIndex + 0.18 * weightKg
    } else {
        3.75 + 0.45 * impedanceIndex + 0.11 * weightKg
    }
    val tbwLiters = rawTbw.coerceIn(weightKg * 0.35, ffm * 0.80)
    val bodyWaterPct = ((tbwLiters / weightKg) * 100.0).coerceIn(35.0, 75.0)

    // 3. Skeletal Muscle Mass (Janssen et al., 2000 MRI-validated BIA equation)
    val rawSm = (impedanceIndex * 0.401) + (if (isMale) 3.825 else 0.0) + (age * -0.071) + 5.102
    val skeletalMuscleKg = rawSm.coerceIn(weightKg * 0.20, ffm * 0.72)
    val skeletalMusclePct = ((skeletalMuscleKg / weightKg) * 100.0).coerceIn(18.0, 62.0)

    // 4. Bone Mineral Mass (physiological fraction of FFM)
    val boneMassKg = (ffm * if (isMale) 0.052 else 0.050).coerceIn(if (isMale) 1.8 else 1.4, if (isMale) 4.8 else 4.0)

    // 5. Protein Rate (% of total body mass from dry non-mineral lean mass)
    val proteinMass = (ffm - tbwLiters - boneMassKg).coerceAtLeast(weightKg * 0.08)
    val proteinPct = ((proteinMass / weightKg) * 100.0).coerceIn(8.0, 30.0)

    // 6. BMR (Katch-McArdle using BIA Fat-Free Mass)
    val bmrKcal = (370.0 + 21.6 * ffm).roundToInt().coerceIn(800, 3800)

    // 7. Metabolic Age (compare Katch-McArdle BMR against Mifflin-St Jeor baseline for age/height/weight/sex)
    val mifflinBmr = 10.0 * weightKg + 6.25 * heightCm - 5.0 * age + (if (isMale) 5.0 else -161.0)
    val ageDelta = ((bmrKcal - mifflinBmr) / 12.0).roundToInt()
    val metabolicAge = (age - ageDelta).coerceIn((age - 15).coerceAtLeast(16), (age + 20).coerceAtMost(85))

    // 8. Visceral Fat Index (1–30 scale)
    val visceralRaw = if (isMale) {
        (bodyFatPct - 10.0) * 0.42 + (bmi - 19.0) * 0.45 + (age - 20) * 0.06
    } else {
        (bodyFatPct - 18.0) * 0.38 + (bmi - 19.0) * 0.40 + (age - 20) * 0.05
    }
    val visceralFat = visceralRaw.roundToInt().coerceIn(1, 30)

    // Healthy thresholds by sex
    val fatLow = if (isMale) 10.0 else 18.0
    val fatHigh = if (isMale) 22.0 else 30.0
    val fatVeryHigh = if (isMale) 26.0 else 35.0

    val smLow = if (isMale) 38.0 else 30.0
    val smHigh = if (isMale) 46.0 else 37.0

    val waterLow = if (isMale) 50.0 else 45.0
    val waterHigh = if (isMale) 65.0 else 60.0

    val boneLow = if (isMale) 2.5 else 1.8
    val boneHigh = if (isMale) 3.8 else 2.9

    // 9. Body Type (9-type Fat × Muscle matrix)
    val fatBand = when {
        bodyFatPct < fatLow -> 0
        bodyFatPct <= fatHigh -> 1
        else -> 2
    }
    val muscleBand = when {
        skeletalMusclePct < smLow -> 0
        skeletalMusclePct <= smHigh -> 1
        else -> 2
    }
    val bodyType = when (fatBand to muscleBand) {
        0 to 0 -> "Thin"
        0 to 1 -> "Lean & Fit"
        0 to 2 -> "Athletic"
        1 to 0 -> "Under-muscled"
        1 to 1 -> "Balanced"
        1 to 2 -> "Muscular"
        2 to 0 -> "Hidden Obese"
        2 to 1 -> "Stocky"
        else -> if (bmi >= 30.0) "Obese" else "Strong & Heavy"
    }

    // 10. Composite Body Score (0–100)
    fun penalty(v: Double, lo: Double, hi: Double, slope: Double): Double = when {
        v < lo -> (lo - v) * slope
        v > hi -> (v - hi) * slope
        else -> 0.0
    }
    val idealFatMid = (fatLow + fatHigh) / 2.0
    val score = (
        98.0
            - abs(bodyFatPct - idealFatMid) * 0.65
            - abs(bmi - 21.7) * 0.9
            - penalty(bmi, 18.5, 24.9, 2.8)
            - penalty(bodyFatPct, fatLow, fatHigh, 1.8)
            - penalty(skeletalMusclePct, smLow, 60.0, 1.6)
            - penalty(bodyWaterPct, waterLow, waterHigh, 1.2)
            - (if (visceralFat > 9) (visceralFat - 9) * 2.2 else 0.0)
        ).roundToInt().coerceIn(35, 99)

    val fatZone = when {
        bodyFatPct < fatLow -> MetricZone.Low to "Lean"
        bodyFatPct <= fatHigh -> MetricZone.Optimal to "Healthy"
        bodyFatPct <= fatVeryHigh -> MetricZone.Elevated to "Elevated"
        else -> MetricZone.High to "High"
    }
    val muscleZone = when {
        skeletalMusclePct < smLow -> MetricZone.Low to "Low"
        skeletalMusclePct <= smHigh -> MetricZone.Optimal to "Standard"
        else -> MetricZone.Optimal to "High"
    }
    val waterZone = when {
        bodyWaterPct < waterLow -> MetricZone.Low to "Low"
        bodyWaterPct <= waterHigh -> MetricZone.Optimal to "Hydrated"
        else -> MetricZone.Optimal to "High"
    }
    val visceralZone = when {
        visceralFat <= 9 -> MetricZone.Optimal to "Healthy"
        visceralFat <= 14 -> MetricZone.Elevated to "Elevated"
        else -> MetricZone.High to "High"
    }
    val boneZone = when {
        boneMassKg < boneLow -> MetricZone.Low to "Low"
        boneMassKg <= boneHigh -> MetricZone.Optimal to "Healthy"
        else -> MetricZone.Optimal to "Strong"
    }
    val proteinZone = when {
        proteinPct < 15.0 -> MetricZone.Low to "Low"
        proteinPct <= 21.0 -> MetricZone.Optimal to "Optimal"
        else -> MetricZone.Optimal to "High"
    }
    val bmrZone = if (bmrKcal >= mifflinBmr * 0.94) MetricZone.Optimal to "Active" else MetricZone.Low to "Moderate"
    val metaAgeZone = when {
        metabolicAge <= age -> MetricZone.Optimal to (if (metabolicAge < age) "${age - metabolicAge}y younger" else "On par")
        metabolicAge <= age + 4 -> MetricZone.Elevated to "+${metabolicAge - age}y"
        else -> MetricZone.High to "+${metabolicAge - age}y"
    }

    val insights = linkedMapOf(
        MetricId.BodyFat to MetricInsight(
            id = MetricId.BodyFat,
            value = bodyFatPct,
            formattedValue = kg1(bodyFatPct),
            secondaryText = "${kg1(fatMass)} kg fat mass",
            zone = fatZone.first,
            zoneLabel = fatZone.second,
            rangeFraction = ((bodyFatPct - 5.0) / 40.0).toFloat().coerceIn(0f, 1f),
            optimalStart = ((fatLow - 5.0) / 40.0).toFloat(),
            optimalEnd = ((fatHigh - 5.0) / 40.0).toFloat(),
            rangeMinLabel = "5%",
            rangeMaxLabel = "45%",
            optimalRangeText = "${fatLow.toInt()}–${fatHigh.toInt()}%",
            explanation = "Estimated share of total body weight stored as fat tissue, derived from your 50 kHz Xiaomi Scale 2 BIA impedance (${impedanceOhms} Ω) using the Sun et al. multicomponent model.",
        ),
        MetricId.SkeletalMuscle to MetricInsight(
            id = MetricId.SkeletalMuscle,
            value = skeletalMuscleKg,
            formattedValue = kg1(skeletalMuscleKg),
            secondaryText = "${kg1(skeletalMusclePct)}% of body weight",
            zone = muscleZone.first,
            zoneLabel = muscleZone.second,
            rangeFraction = ((skeletalMusclePct - 20.0) / 35.0).toFloat().coerceIn(0f, 1f),
            optimalStart = ((smLow - 20.0) / 35.0).toFloat(),
            optimalEnd = ((smHigh - 20.0) / 35.0).toFloat(),
            rangeMinLabel = "20%",
            rangeMaxLabel = "55%",
            optimalRangeText = "${smLow.toInt()}–${smHigh.toInt()}%",
            explanation = "Whole-body skeletal muscle mass attached to bones that drives movement and resting metabolism, estimated via the MRI-validated Janssen et al. BIA equation.",
        ),
        MetricId.BodyWater to MetricInsight(
            id = MetricId.BodyWater,
            value = bodyWaterPct,
            formattedValue = kg1(bodyWaterPct),
            secondaryText = "${kg1(tbwLiters)} L total water",
            zone = waterZone.first,
            zoneLabel = waterZone.second,
            rangeFraction = ((bodyWaterPct - 35.0) / 40.0).toFloat().coerceIn(0f, 1f),
            optimalStart = ((waterLow - 35.0) / 40.0).toFloat(),
            optimalEnd = ((waterHigh - 35.0) / 40.0).toFloat(),
            rangeMinLabel = "35%",
            rangeMaxLabel = "75%",
            optimalRangeText = "${waterLow.toInt()}–${waterHigh.toInt()}%",
            explanation = "Total body water percentage estimated from electrical conductivity across lean tissue (Sun et al.). Daily fluctuations are normal depending on hydration, meals, and workouts.",
        ),
        MetricId.Bmi to buildBmiInsight(bmi, idealWeight),
        MetricId.VisceralFat to MetricInsight(
            id = MetricId.VisceralFat,
            value = visceralFat.toDouble(),
            formattedValue = "$visceralFat",
            secondaryText = "Scale 1–30",
            zone = visceralZone.first,
            zoneLabel = visceralZone.second,
            rangeFraction = ((visceralFat - 1.0) / 24.0).toFloat().coerceIn(0f, 1f),
            optimalStart = 0f,
            optimalEnd = (8.0 / 24.0).toFloat(),
            rangeMinLabel = "1",
            rangeMaxLabel = "25+",
            optimalRangeText = "1–9",
            explanation = "Estimates fat stored deep around abdominal organs. Scores of 1–9 are considered healthy, 10–14 elevated, and 15+ high.",
        ),
        MetricId.Bmr to MetricInsight(
            id = MetricId.Bmr,
            value = bmrKcal.toDouble(),
            formattedValue = "$bmrKcal",
            secondaryText = "kcal/day at rest",
            zone = bmrZone.first,
            zoneLabel = bmrZone.second,
            rangeFraction = ((bmrKcal - 1000.0) / 1600.0).toFloat().coerceIn(0f, 1f),
            optimalStart = 0.25f,
            optimalEnd = 0.85f,
            rangeMinLabel = "1000",
            rangeMaxLabel = "2600",
            optimalRangeText = "~${mifflinBmr.roundToInt()} kcal expected",
            explanation = "Basal Metabolic Rate calculated with the Katch-McArdle formula using your BIA Fat-Free Mass (${kg1(ffm)} kg). This is the energy your body burns per day at complete rest.",
        ),
        MetricId.BoneMass to MetricInsight(
            id = MetricId.BoneMass,
            value = boneMassKg,
            formattedValue = kg1(boneMassKg),
            secondaryText = "Estimated bone minerals",
            zone = boneZone.first,
            zoneLabel = boneZone.second,
            rangeFraction = ((boneMassKg - 1.2) / 3.4).toFloat().coerceIn(0f, 1f),
            optimalStart = ((boneLow - 1.2) / 3.4).toFloat(),
            optimalEnd = ((boneHigh - 1.2) / 3.4).toFloat(),
            rangeMinLabel = "1.2 kg",
            rangeMaxLabel = "4.6 kg",
            optimalRangeText = "${kg1(boneLow)}–${kg1(boneHigh)} kg",
            explanation = "Estimated weight of bone mineral content (calcium and other minerals) derived from your lean body mass. BIA provides an estimate rather than a medical DEXA bone density scan.",
        ),
        MetricId.Protein to MetricInsight(
            id = MetricId.Protein,
            value = proteinPct,
            formattedValue = kg1(proteinPct),
            secondaryText = "${kg1(proteinMass)} kg dry protein",
            zone = proteinZone.first,
            zoneLabel = proteinZone.second,
            rangeFraction = ((proteinPct - 10.0) / 16.0).toFloat().coerceIn(0f, 1f),
            optimalStart = ((15.0 - 10.0) / 16.0).toFloat(),
            optimalEnd = ((21.0 - 10.0) / 16.0).toFloat(),
            rangeMinLabel = "10%",
            rangeMaxLabel = "26%",
            optimalRangeText = "15–21%",
            explanation = "Protein percentage of total weight derived from dry lean tissue (fat-free mass minus body water and bone minerals). Supports muscle maintenance and recovery.",
        ),
        MetricId.LeanMass to MetricInsight(
            id = MetricId.LeanMass,
            value = ffm,
            formattedValue = kg1(ffm),
            secondaryText = "${kg1(ffm / weightKg * 100)}% fat-free mass",
            zone = MetricZone.Optimal,
            zoneLabel = "Fat-free",
            rangeFraction = ((ffm / weightKg - 0.55) / 0.35).toFloat().coerceIn(0f, 1f),
            optimalStart = 0.35f,
            optimalEnd = 0.85f,
            rangeMinLabel = "55%",
            rangeMaxLabel = "90%",
            optimalRangeText = "70–85% of weight",
            explanation = "Everything in your body other than fat tissue: skeletal & smooth muscles, water, bones, and organs.",
        ),
        MetricId.MetabolicAge to MetricInsight(
            id = MetricId.MetabolicAge,
            value = metabolicAge.toDouble(),
            formattedValue = "$metabolicAge",
            secondaryText = "Actual age $age yrs",
            zone = metaAgeZone.first,
            zoneLabel = metaAgeZone.second,
            rangeFraction = ((metabolicAge - 16.0) / 60.0).toFloat().coerceIn(0f, 1f),
            optimalStart = 0f,
            optimalEnd = ((age - 16.0) / 60.0).toFloat().coerceIn(0.1f, 0.9f),
            rangeMinLabel = "16",
            rangeMaxLabel = "76",
            optimalRangeText = "≤ $age yrs",
            explanation = "Compares your lean-mass BMR against typical metabolic rates for your age group. Building lean muscle generally lowers metabolic age.",
        ),
        MetricId.IdealWeight to buildIdealWeightInsight(weightKg, idealWeight),
        MetricId.Impedance to MetricInsight(
            id = MetricId.Impedance,
            value = impedanceOhms.toDouble(),
            formattedValue = "$impedanceOhms",
            secondaryText = "50 kHz foot-to-foot BIA",
            zone = MetricZone.Optimal,
            zoneLabel = "Sensor",
            rangeFraction = ((impedanceOhms - 250.0) / 700.0).toFloat().coerceIn(0f, 1f),
            optimalStart = 0.2f,
            optimalEnd = 0.7f,
            rangeMinLabel = "250 Ω",
            rangeMaxLabel = "950 Ω",
            optimalRangeText = "380–750 Ω typical",
            explanation = "Raw bioelectrical resistance measured directly by the four stainless-steel ITO electrodes on your Xiaomi Scale 2. Lower resistance indicates more water-rich lean muscle.",
        ),
    )

    return BodyComposition(
        weightKg = weightKg,
        impedanceOhms = impedanceOhms,
        bmi = bmi,
        idealWeightKg = idealWeight,
        bodyFatPct = bodyFatPct,
        fatMassKg = fatMass,
        fatFreeMassKg = ffm,
        skeletalMuscleKg = skeletalMuscleKg,
        skeletalMusclePct = skeletalMusclePct,
        bodyWaterPct = bodyWaterPct,
        bodyWaterLiters = tbwLiters,
        boneMassKg = boneMassKg,
        proteinPct = proteinPct,
        visceralFatIndex = visceralFat,
        bmrKcal = bmrKcal,
        metabolicAge = metabolicAge,
        bodyScore = score,
        bodyType = bodyType,
        insights = insights,
    )
}

private fun buildBmiInsight(bmi: Double, idealWeight: Double): MetricInsight {
    val (zone, label) = when {
        bmi < 18.5 -> MetricZone.Low to "Underweight"
        bmi < 25.0 -> MetricZone.Optimal to "Healthy"
        bmi < 30.0 -> MetricZone.Elevated to "Overweight"
        else -> MetricZone.High to "Obese"
    }
    return MetricInsight(
        id = MetricId.Bmi,
        value = bmi,
        formattedValue = kg1(bmi),
        secondaryText = "Ideal ${kg1(idealWeight)} kg",
        zone = zone,
        zoneLabel = label,
        rangeFraction = ((bmi - 14.0) / 24.0).toFloat().coerceIn(0f, 1f),
        optimalStart = ((18.5 - 14.0) / 24.0).toFloat(),
        optimalEnd = ((25.0 - 14.0) / 24.0).toFloat(),
        rangeMinLabel = "14",
        rangeMaxLabel = "38",
        optimalRangeText = "18.5–24.9",
        explanation = "Body Mass Index (weight divided by height squared). Useful alongside body fat and skeletal muscle to distinguish lean mass from excess fat.",
    )
}

private fun buildIdealWeightInsight(weightKg: Double, idealWeight: Double): MetricInsight {
    val diff = weightKg - idealWeight
    val diffText = when {
        abs(diff) < 0.2 -> "Right at ideal"
        diff > 0 -> "+${kg1(diff)} kg above"
        else -> "${kg1(abs(diff))} kg below"
    }
    val zone = when {
        abs(diff) <= idealWeight * 0.10 -> MetricZone.Optimal
        abs(diff) <= idealWeight * 0.22 -> MetricZone.Elevated
        else -> MetricZone.High
    }
    return MetricInsight(
        id = MetricId.IdealWeight,
        value = idealWeight,
        formattedValue = kg1(idealWeight),
        secondaryText = diffText,
        zone = zone,
        zoneLabel = if (zone == MetricZone.Optimal) "In range" else diffText,
        rangeFraction = ((weightKg / idealWeight - 0.70) / 0.65).toFloat().coerceIn(0f, 1f),
        optimalStart = 0.30f,
        optimalEnd = 0.62f,
        rangeMinLabel = "${kg1(idealWeight * 0.75)}",
        rangeMaxLabel = "${kg1(idealWeight * 1.35)}",
        optimalRangeText = "${kg1(idealWeight * 0.88)}–${kg1(idealWeight * 1.12)} kg",
        explanation = "Reference midpoint corresponding to a healthy BMI of 21.7 for your height. Treat it as a broad guide alongside body fat and muscle mass.",
    )
}
