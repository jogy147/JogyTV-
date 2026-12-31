package de.jogy.tv
import org.junit.Test
import org.junit.Assert.*
class GroupSettingsTest {
    @Test fun orderPinnedAndHidden(){
        assertEquals(listOf("B","A","D"),GroupSettings.order(listOf("A","B","C","D"),listOf("missing","B","B"),setOf("C")))
    }
    @Test fun hiddenItemsRemoved(){
        val a=Channel("a","http://example.invalid/a","DE")
        assertEquals(listOf(a),GroupSettings.visible(listOf(a,a.copy(group="FR")),setOf("FR")))
    }
}
