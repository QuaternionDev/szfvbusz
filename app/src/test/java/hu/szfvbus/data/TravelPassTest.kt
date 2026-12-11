package hu.szfvbus.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TravelPassTest {
    @Test
    fun passAppOpensOnlyForElectronicPass() {
        assertEquals(PassApp.SIMPLE, Prefs(passType = PassType.ELECTRONIC, passApp = PassApp.SIMPLE).passAppToOpen)
        // Papír alapú vagy hiányzó bérletnél, illetve alkalmazás nélkül nincs Bérletem gomb.
        assertNull(Prefs(passType = PassType.PAPER, passApp = PassApp.SIMPLE).passAppToOpen)
        assertNull(Prefs(passType = null, passApp = PassApp.MOBILJEGY).passAppToOpen)
        assertNull(Prefs(passType = PassType.ELECTRONIC, passApp = null).passAppToOpen)
    }

    @Test
    fun passAppPackagesAreTheGooglePlayIds() {
        assertEquals("hu.nemzetimobilfizetes.mobiljegyapp", PassApp.MOBILJEGY.packageName)
        assertEquals("com.otpmobil.simple.phoenix", PassApp.SIMPLE.packageName)
    }
}
