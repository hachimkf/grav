package com.grav.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class BodyMetricsTest {
    private val today = LocalDate.of(2026, 12, 3)

    @Test
    fun `computes realistic full Xiaomi Scale 2 metrics for adult male`() {
        val profile = UserProfile(name = "Alex", goalKg = 75.0, heightCm = 178.0, birthYear = 1996, sex = BiologicalSex.Male)
        val comp = computeBodyComposition(weightKg = 78.0, impedanceOhms = 490, profile = profile, today = today)
        assertNotNull(comp)
        comp!!
        assertEquals(24.62, comp.bmi, 0.1)
        assertEquals(68.75, comp.idealWeightKg, 0.2)
        assertTrue("Body fat ${comp.bodyFatPct} should be in realistic range", comp.bodyFatPct in 18.0..24.0)
        assertTrue("Skeletal muscle ${comp.skeletalMuscleKg} kg should be realistic", comp.skeletalMuscleKg in 30.0..36.0)
        assertTrue("Body water ${comp.bodyWaterPct}% should be realistic", comp.bodyWaterPct in 53.0..61.0)
        assertTrue("Bone mass ${comp.boneMassKg} kg should be realistic", comp.boneMassKg in 2.6..3.8)
        assertTrue("Protein ${comp.proteinPct}% should be realistic", comp.proteinPct in 14.0..22.0)
        assertTrue("BMR ${comp.bmrKcal} should be realistic", comp.bmrKcal in 1550..1850)
        assertTrue("Visceral fat ${comp.visceralFatIndex} should be 1..15", comp.visceralFatIndex in 5..12)
        assertTrue("Metabolic age ${comp.metabolicAge} should be near 30", comp.metabolicAge in 22..38)
        assertTrue("Body score ${comp.bodyScore} should be healthy", comp.bodyScore in 70..99)
        assertEquals(12, comp.insights.size)
        assertEquals(490, comp.impedanceOhms)
    }

    @Test
    fun `computes realistic full Xiaomi Scale 2 metrics for adult female`() {
        val profile = UserProfile(name = "Maya", goalKg = 58.0, heightCm = 165.0, birthYear = 1998, sex = BiologicalSex.Female)
        val comp = computeBodyComposition(weightKg = 62.0, impedanceOhms = 590, profile = profile, today = today)
        assertNotNull(comp)
        comp!!
        assertEquals(22.77, comp.bmi, 0.1)
        assertTrue("Body fat ${comp.bodyFatPct} should be realistic", comp.bodyFatPct in 24.0..32.0)
        assertTrue("Skeletal muscle ${comp.skeletalMuscleKg} kg should be realistic", comp.skeletalMuscleKg in 19.0..24.0)
        assertTrue("Body water ${comp.bodyWaterPct}% should be realistic", comp.bodyWaterPct in 47.0..55.0)
        assertTrue("Bone mass ${comp.boneMassKg} kg should be realistic", comp.boneMassKg in 1.9..2.7)
        assertTrue("BMR ${comp.bmrKcal} should be realistic", comp.bmrKcal in 1200..1500)
        assertTrue("Body score ${comp.bodyScore} should be high", comp.bodyScore in 75..99)
    }

    @Test
    fun `returns null BIA when profile biometrics or impedance are missing or invalid`() {
        val incomplete = UserProfile(name = "Alex", heightCm = 178.0)
        assertNull(computeBodyComposition(78.0, 490, incomplete, today))
        assertNotNull(computeBasicBmi(78.0, incomplete))

        val complete = UserProfile(heightCm = 178.0, birthYear = 1996, sex = BiologicalSex.Male)
        assertNull(computeBodyComposition(78.0, 0, complete, today))
        assertNull(computeBodyComposition(78.0, 2500, complete, today))
        assertNull(computeBodyComposition(0.0, 490, complete, today))
    }

    @Test
    fun `higher impedance yields higher body fat for same demographics`() {
        val profile = UserProfile(heightCm = 178.0, birthYear = 1996, sex = BiologicalSex.Male)
        val lean = computeBodyComposition(76.0, 430, profile, today)!!
        val higherFat = computeBodyComposition(76.0, 620, profile, today)!!
        assertTrue(higherFat.bodyFatPct > lean.bodyFatPct)
        assertTrue(lean.skeletalMuscleKg > higherFat.skeletalMuscleKg)
        assertTrue(lean.bodyWaterPct > higherFat.bodyWaterPct)
    }
}
