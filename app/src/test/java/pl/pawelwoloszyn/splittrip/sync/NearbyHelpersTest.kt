package pl.pawelwoloszyn.splittrip.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Części Nearby, które da się sprawdzić bez telefonów. */
class NearbyHelpersTest {

    private fun roundTrip(message: String, maxPart: Int): String? {
        val joiner = PartsJoiner()
        val parts = splitIntoParts(message, maxPart)
        parts.dropLast(1).forEach { assertNull(joiner.add(it)) }
        return joiner.add(parts.last())
    }

    @Test
    fun wiadomosc_pocieta_na_paczki_wraca_w_calosci() {
        val message = "Zażółć gęślą jaźń ".repeat(500)
        assertEquals(message, roundTrip(message, 7)) // 7 bajtów trafia w środek polskich liter
        assertEquals(message, roundTrip(message, 30_000))
        assertEquals("abcdef", roundTrip("abcdef", 3)) // długość równa wielokrotności paczki
        assertEquals("", roundTrip("", 3))
    }

    @Test
    fun jeden_sklejacz_obsluguje_kolejne_wiadomosci() {
        val joiner = PartsJoiner()
        assertEquals("jeden", joiner.add(splitIntoParts("jeden").single()))
        assertEquals("dwa", joiner.add(splitIntoParts("dwa").single()))
    }

    @Test
    fun laczy_sie_dokladnie_jeden_z_dwoch_telefonow() {
        val a = PhoneName.forTrip("trip-123-abc")
        val b = PhoneName.parse(PhoneName.forTrip("trip-123-abc").toString())
        assertNotEquals(a.number, b.number)
        assertTrue(a.matches(b) && b.matches(a))
        assertTrue(a.startsBefore(b) != b.startsBefore(a))
    }

    @Test
    fun telefon_z_innym_wyjazdem_jest_pomijany_a_dolaczajacy_szuka_kazdego() {
        val mazury = PhoneName.forTrip("aaaaaaaa-1")
        val tatry = PhoneName.forTrip("bbbbbbbb-1")
        val newcomer = PhoneName.forTrip(null)
        assertFalse(mazury.matches(tatry))
        assertTrue(newcomer.matches(tatry) && newcomer.startsBefore(tatry))
    }

    @Test
    fun zgody_zaleza_od_wersji_androida() {
        fun names(sdk: Int) = nearbyPermissions(sdk).map { it.substringAfterLast('.') }
        assertEquals(listOf("ACCESS_COARSE_LOCATION"), names(26))
        assertEquals(listOf("ACCESS_COARSE_LOCATION", "ACCESS_FINE_LOCATION"), names(30))
        assertTrue("BLUETOOTH_SCAN" in names(31) && "ACCESS_FINE_LOCATION" in names(32))
        assertFalse(names(33).any { "LOCATION" in it })
        assertTrue("NEARBY_WIFI_DEVICES" in names(33))
        assertTrue("ACCESS_LOCAL_NETWORK" in names(37))
    }
}
