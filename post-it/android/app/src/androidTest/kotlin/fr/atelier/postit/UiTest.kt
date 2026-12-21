package fr.atelier.postit

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.regex.Pattern

/** À lancer sur un émulateur ou un téléphone. Les captures vont dans files/captures de l'appli. */
class UiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val store get() = NoteStore.get(app)

    private fun file(name: String) = File(app.getExternalFilesDir("captures"), "$name.png")
    private fun shot(name: String) { rule.waitForIdle(); device.takeScreenshot(file(name)) }

    /** Avec « -e garder oui », le widget reste en place pour vérifier qu'il survit à un redémarrage. */
    private val keep get() = InstrumentationRegistry.getArguments().getString("garder") == "oui"

    /** Attend un élément, en écartant les alertes de lenteur d'un émulateur sans accélération. */
    private fun waitFor(what: String, by: BySelector): UiObject2 {
        val end = System.currentTimeMillis() + 120_000
        while (System.currentTimeMillis() < end) {
            device.findObject(By.text("Wait"))?.click()
            device.wait(Until.findObject(by), 3_000)?.let { return it }
        }
        device.takeScreenshot(file("echec"))
        throw AssertionError("introuvable : $what")
    }

    @After fun clean() = if (keep) Unit else store.notes.value.forEach { store.remove(it.id) }

    @Test fun creerEcrireStylerSupprimer() {
        shot("vide")
        rule.onNodeWithContentDescription("Nouveau post-it").performClick()
        rule.onNodeWithContentDescription("Texte du post-it").performTextInput("Acheter du pain à 18 h")
        rule.onNodeWithContentDescription("Cœur").performScrollTo().performClick()
        rule.onNodeWithText("Pacifico").performScrollTo().performClick()
        rule.onNodeWithContentDescription("#FF8A80").performScrollTo().performClick()
        rule.waitForIdle()
        val n = store.notes.value.first { it.text.startsWith("Acheter") }
        assertEquals(listOf("heart", "pacifico", "#FF8A80"), listOf(n.shape, n.font, n.paper))
        rule.onNodeWithContentDescription("Texte du post-it").performScrollTo()
        shot("editeur")
        // Modification venue du PC pendant que l'éditeur est ouvert.
        store.mergeIn(listOf(n.edited { it.copy(text = "Texte du PC") }))
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Texte du PC").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Supprimer").performClick()
        rule.onAllNodesWithText("Supprimer").onLast().performClick()
        rule.waitForIdle()
        assertNull(store.find(n.id))
        rule.onNodeWithText("Mes post-it").assertExists()
    }

    @Test fun listeEtFormes() {
        val style = Style.get(app)
        val texts = listOf("Acheter\ndu pain\nà 18 h €", "Idées cadeaux", "Dentiste\n14 h", "Je t’aime", "Bravo !", "Rappeler maman 🎉 avant ce soir sans faute, elle attend des nouvelles")
        val notes = style.shapes.keys.mapIndexed { i, s ->
            val n = store.create()
            store.edit(n.id) { it.copy(text = texts[i], shape = s, font = style.fonts[i * 2].id, paper = style.papers[(i * 3) % 9]) }
            store.find(n.id)!!
        }
        shot("liste")
        val sheet = Bitmap.createBitmap(1500, 520, Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet).apply { drawColor(0xFF667788.toInt()) }
        notes.forEachIndexed { i, n ->
            c.drawBitmap(NoteRenderer.render(app, n, 240, 240, 1.5f), 5f + i * 248, 5f, null)
            c.drawBitmap(NoteRenderer.render(app, n, 240, 130, 1.5f), 5f + i * 248, 255f, null)
            c.drawBitmap(NoteRenderer.render(app, n, 100, 100, 1.5f), 5f + i * 248, 400f, null)
        }
        file("formes").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Parcours complet : bouton Épingler, accord du système, widget lié et à jour, puis suppression. */
    @Test fun epinglerSurLAccueil() {
        val n = store.create()
        store.edit(n.id) { it.copy(text = "Dentiste 14 h", shape = "star") }
        rule.waitUntil(10_000) { rule.onAllNodesWithContentDescription("Dentiste 14 h").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Dentiste 14 h").performClick()
        rule.onNodeWithText("Épingler").performClick()
        val add = waitFor("bouton Ajouter", By.clickable(true).text(Pattern.compile("(?i)(add to home screen|add automatically|ajouter.*)")))
        device.takeScreenshot(file("epingler"))
        val manager = AppWidgetManager.getInstance(app)
        val me = ComponentName(app, NoteWidget::class.java)
        val before = manager.getAppWidgetIds(me).size
        add.click()
        rule.waitUntil(60_000) { manager.getAppWidgetIds(me).size > before }
        device.pressHome()
        waitFor("widget dessiné", By.desc("Dentiste 14 h"))
        device.takeScreenshot(file("accueil"))
        if (keep) return
        store.edit(n.id) { it.copy(text = "Dentiste 15 h") }
        NoteWidget.updateAll(app)
        waitFor("widget mis à jour", By.desc("Dentiste 15 h"))
        store.remove(n.id)
        NoteWidget.updateAll(app)
        waitFor("widget d'une note supprimée", By.textStartsWith("Post-it supprimé"))
    }
}
