package com.dayiroglu.ollo

import com.dayiroglu.ollo.VoiceChange.Change
import com.dayiroglu.ollo.VoiceChange.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceChangeTest {
    private fun tr(said: String) = VoiceChange.parse(said, "tr")

    @Test
    fun turkish() {
        assertEquals(Change(Kind.COLOR, 1), tr("aracın rengini mavi yap"))
        assertEquals(Change(Kind.COLOR, 3), tr("arabayı sarı yap"))
        assertEquals(Change(Kind.CAR, 1, 2), tr("aracı sedan 2 yap"))
        assertEquals(Change(Kind.WEATHER, 2), tr("havayı bulutlu yap"))
        assertEquals(Change(Kind.WEATHER, 4), tr("havayı karlı yap"))
        assertEquals(Change(Kind.WEATHER, 0), tr("havayı otomatik yap"))
        assertEquals(Change(Kind.TIME, 3), tr("sahneyi gece yap"))
        assertEquals(Change(Kind.PLACE, 1), tr("yolu şehir yap"))
        assertEquals(Change(Kind.PLACE, 5), tr("yolu bozkır 2 yap"))
        assertEquals(Change(Kind.PLACE, 6), tr("yolu şehir iki yap"))
        assertEquals(Change(Kind.THEME, 1), tr("renkli temaya geç"))
        assertEquals(Change(Kind.THEME, 2), tr("sahne temasını aç"))
    }

    @Test
    fun leavesOtherSentences() {
        for (said in listOf("hava durumu", "hava nasıl", "gece modu", "müzik aç", "sarı gelin şarkısını aç", "annemi ara")) {
            assertNull(said, tr(said))
        }
    }

    @Test
    fun youtubeAndSettings() {
        assertEquals("Sarı Gelin", VoiceChange.youtube("YouTube'dan Sarı Gelin şarkısını aç", "tr"))
        assertEquals("Tarkan", VoiceChange.youtube("YouTube'den Tarkan aç", "tr"))
        assertNull(VoiceChange.youtube("YouTube aç", "tr"))
        assertNull(VoiceChange.youtube("müzik aç", "tr"))
        assertEquals("Yesterday", VoiceChange.youtube("play Yesterday on YouTube", "en"))
        assertEquals(3, VoiceChange.settingsPage("araç ayarlarını aç", "tr"))
        assertEquals(0, VoiceChange.settingsPage("görünüm ayarlarını aç", "tr"))
        assertNull(VoiceChange.settingsPage("ayarları aç", "tr"))
        assertNull(VoiceChange.settingsPage("wifi ayarlarını aç", "tr"))
    }

    @Test
    fun english() {
        assertEquals(Change(Kind.COLOR, 1), VoiceChange.parse("make the car blue", "en"))
        assertEquals(Change(Kind.WEATHER, 3), VoiceChange.parse("make the weather rainy", "en"))
        assertNull(VoiceChange.parse("what is the weather", "en"))
    }
}
