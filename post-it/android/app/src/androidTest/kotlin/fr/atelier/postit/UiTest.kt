package fr.atelier.postit

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.StaleObjectException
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
    /** Laisse le clavier finir de s'ouvrir : il fait défiler l'écran. */
    private fun settle() { rule.waitForIdle(); Thread.sleep(4_000); rule.waitForIdle() }
    private fun shot(name: String) { device.findObject(By.text("Wait"))?.click(); rule.waitForIdle(); device.takeScreenshot(file(name)) }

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

    /** Le lanceur pose le widget où il a de la place, souvent sur la deuxième page : on regarde les deux. */
    private fun waitForWidget(what: String, by: BySelector): UiObject2 {
        val end = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < end) {
            device.findObject(By.text("Wait"))?.click()
            device.pressHome()
            device.wait(Until.findObject(by), 6_000)?.let { return it }
            device.swipe(device.displayWidth * 9 / 10, device.displayHeight / 2, device.displayWidth / 10, device.displayHeight / 2, 20)
            device.wait(Until.findObject(by), 6_000)?.let { return it }
        }
        device.takeScreenshot(file("echec"))
        throw AssertionError("introuvable : $what")
    }

    @After fun clean() = if (keep) Unit else store.notes.value.forEach { n -> store.edit(n.id) { it.copy(locked = false) }; store.trash(n.id); store.purge(n.id) }

    @Test fun creerEcrireStylerSupprimer() {
        shot("vide")
        rule.onNodeWithContentDescription("Nouveau post-it").performClick()
        rule.onNodeWithContentDescription("Texte du post-it").performTextInput("Acheter du pain à 18 h")
        rule.onNodeWithContentDescription("Cœur").performScrollTo().performClick()
        settle()
        rule.onNodeWithText("Motif").performScrollTo() // les couleurs sont dans une rangée qui défile à part
        settle()
        rule.onNodeWithContentDescription("#FF8A80").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("#FF8A80", store.notes.value.first { it.visible }.paper)
        shot("papier")
        rule.onNodeWithText("Texte").performScrollTo().performClick()
        rule.onNodeWithText("Pacifico").performScrollTo().performClick()
        rule.onNodeWithText("Gras").performScrollTo().performClick()
        shot("texte")
        rule.onNodeWithText("Options").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Catégorie").performScrollTo().performTextInput("Mais")
        settle()
        rule.onNodeWithContentDescription("Catégorie").performTextInput("on") // le curseur doit être resté à la fin
        shot("options")
        rule.waitForIdle()
        val n = store.notes.value.first { it.text.startsWith("Acheter") }
        assertEquals(listOf("heart", "pacifico", "#FF8A80", true, "Maison"), listOf(n.shape, n.font, n.paper, n.bold, n.category))
        rule.onNodeWithContentDescription("Texte du post-it").assertIsDisplayed()
        shot("editeur")
        // Modification venue du PC pendant que l'éditeur est ouvert.
        store.mergeIn(listOf(n.edited { it.copy(text = "Texte du PC") }))
        rule.waitUntil(10_000) { rule.onAllNodesWithText("Texte du PC").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Supprimer").performClick()
        rule.onAllNodesWithText("Supprimer").onLast().performClick()
        rule.waitForIdle()
        assertNull(store.find(n.id))
        rule.onNodeWithText("Mes post-it").assertExists()
        // Rien n'est perdu : la corbeille le rend.
        rule.onNodeWithText("Corbeille (1)").performClick()
        shot("corbeille")
        rule.onNodeWithText("Restaurer").performClick()
        rule.waitForIdle()
        assertNotNull(store.find(n.id))
    }

    @Test fun casesDessinEtVerrou() {
        rule.onNodeWithContentDescription("Nouveau post-it").performClick()
        val text = rule.onNodeWithContentDescription("Texte du post-it")
        text.performTextInput("pain")
        rule.onNodeWithText("☑ Cases").performClick()
        text.performTextInput("\n")
        text.performTextInput("lait")
        fun note() = store.notes.value.single { it.visible }
        assertEquals("☐ pain\n☐ lait", note().text)
        text.performTouchInput { click(androidx.compose.ui.geometry.Offset(12f, 24f)) }
        rule.waitForIdle()
        assertEquals("☑ pain\n☐ lait", note().text)
        rule.onNodeWithText("✏️ Dessiner").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Trait #C81E3A").performClick()
        rule.onNodeWithContentDescription("Zone de dessin").performTouchInput {
            down(center); repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(width / 40f, if (it % 2 == 0) 40f else -40f)) }; up()
        }
        shot("dessin")
        rule.onNodeWithText("Enregistrer").performClick()
        rule.waitForIdle()
        assertTrue(ImageStore.get(app).has(note().drawing))
        rule.onNodeWithText("Options").performScrollTo().performClick()
        rule.onNodeWithText("🔒 Verrouiller").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Supprimer").assertDoesNotExist()
        shot("verrou")
        store.trash(note().id)
        assertEquals(1, store.notes.value.count { it.visible })
    }

    @Test fun rappelNotifieEtLaisseLePostIt() {
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(app.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val n = store.create()
        store.edit(n.id) { it.copy(text = "Appeler Paul", remind = System.currentTimeMillis() + 20_000) }
        Reminders.refresh(app)
        device.pressHome()
        val manager = app.getSystemService(android.app.NotificationManager::class.java)
        val end = System.currentTimeMillis() + 120_000
        while (manager.activeNotifications.none { it.tag == n.id } && System.currentTimeMillis() < end) Thread.sleep(500)
        assertTrue("notification reçue", manager.activeNotifications.any { it.tag == n.id })
        device.openNotification(); Thread.sleep(3000); device.takeScreenshot(file("rappel")); device.pressHome()
        assertNotNull(store.find(n.id))
        manager.cancelAll()
    }

    @Test fun listeEtFormes() {
        val style = Style.get(app)
        val photo = Bitmap.createBitmap(400, 250, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF4AA3DF.toInt()); Canvas(this).drawCircle(200f, 125f, 70f, android.graphics.Paint().apply { color = 0xFFFFE66D.toInt() }) }
        val hash = Photos.save(app, photo, Bitmap.CompressFormat.JPEG)!!
        val texts = listOf("Acheter\ndu pain\nà 18 h €", "Idées cadeaux", "Dentiste\n14 h", "Je t’aime", "Bravo !", "Rappeler maman 🎉 avant ce soir sans faute, elle attend des nouvelles", "Nuage", "Bravo Léa", "Par ici", "Soldes -20 %", "☑ pain\n☐ lait")
        val notes = style.shapes.keys.mapIndexed { i, s ->
            val n = store.create()
            store.edit(n.id) { it.copy(text = texts[i], shape = s, font = style.fonts[i * 2 % 12].id, paper = style.papers[(i * 3) % 9],
                pattern = style.patterns.keys.elementAt(i % 4), pin = style.pins.keys.elementAt(i % 3), alpha = if (i == 6) 50 else 100, photo = if (i == 8) hash else "") }
            store.find(n.id)!!
        }
        shot("liste")
        val sheet = Bitmap.createBitmap(2740, 520, Bitmap.Config.ARGB_8888)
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
        val manager = AppWidgetManager.getInstance(app)
        val me = ComponentName(app, NoteWidget::class.java)
        val before = manager.getAppWidgetIds(me).size
        // Une place libre se remplit directement ; sinon, le lanceur demande l'accord.
        val direct = NoteWidget.placeFor(app, n.id).first == NoteWidget.Companion.Place.FREE || NoteWidget.placeFor(app, n.id).first == NoteWidget.Companion.Place.SHOWN
        rule.onNodeWithText("Épingler").performClick()
        if (!direct) {
            val addButton = By.clickable(true).text(Pattern.compile("(?i)(add to home screen|add automatically|ajouter.*)"))
            val add = waitFor("bouton Ajouter", addButton)
            device.takeScreenshot(file("epingler"))
            // La fenêtre du système a pu se redessiner : on reprend le bouton juste avant d'appuyer.
            try { add.click() } catch (_: StaleObjectException) { waitFor("bouton Ajouter", addButton).click() }
            rule.waitUntil(60_000) { manager.getAppWidgetIds(me).size > before }
        } else assertEquals(before, manager.getAppWidgetIds(me).size)
        waitForWidget("widget dessiné", By.desc("Dentiste 14 h"))
        device.takeScreenshot(file("accueil"))
        if (keep) return
        store.edit(n.id) { it.copy(text = "Dentiste 15 h") }
        NoteWidget.updateAll(app)
        waitFor("widget mis à jour", By.desc("Dentiste 15 h"))
        store.trash(n.id)
        NoteWidget.updateAll(app)
        waitFor("widget d'une note supprimée", By.textStartsWith("Post-it supprimé"))
        // Un post-it venu du PC prend la place libérée, sans passer par le lanceur.
        val count = manager.getAppWidgetIds(me).size
        val pc = Note.create(Style.get(app), System.currentTimeMillis()).copy(text = "Venu du PC", shape = "heart")
        store.mergeIn(listOf(pc))
        NoteWidget.updateAll(app)
        waitFor("post-it du PC dans la place libre", By.desc("Venu du PC"))
        device.takeScreenshot(file("place"))
        assertEquals(count, manager.getAppWidgetIds(me).size)
        assertEquals(NoteWidget.Companion.Place.SHOWN, NoteWidget.placeFor(app, pc.id).first)
    }
}
