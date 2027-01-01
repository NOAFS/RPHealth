package io.github.noafs.rphealth

import android.content.ClipboardManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import io.github.noafs.rphealth.core.Appraisal
import io.github.noafs.rphealth.core.Attribute
import io.github.noafs.rphealth.core.Aura
import io.github.noafs.rphealth.core.Figure
import io.github.noafs.rphealth.core.BookSpell
import io.github.noafs.rphealth.core.Item
import io.github.noafs.rphealth.core.RegionProgress
import io.github.noafs.rphealth.core.Slot
import io.github.noafs.rphealth.core.Turn
import io.github.noafs.rphealth.core.HeroStatus
import io.github.noafs.rphealth.core.SpellEffect
import io.github.noafs.rphealth.core.Weight
import io.github.noafs.rphealth.reading.Web
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertFalse
import io.github.noafs.rphealth.backup.CloudState
import org.junit.Assert.assertEquals
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import io.github.noafs.rphealth.sound.Volume
import io.github.noafs.rphealth.sound.chosenVolume
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

class TestApp : RPHealthApp() {
    override fun vault() = MemoryVault()
    override fun readingVault() = MemoryVault()
    override fun web() = Web { url, type, body, token -> (if ("/login/v2" in url) fakeNextcloud else fakeHardcover).post(url, type, body, token) }
    override fun cloudVault() = cloudSecret
    override fun dav() = fakeCloud
    override fun speaker() = fakeSpeaker
}

/** Recorre la app real de principio a fin. Las capturas quedan en app/build/capturas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = TestApp::class, qualifiers = "w393dp-h851dp-xhdpi")
class AppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val model get() = androidx.lifecycle.ViewModelProvider(rule.activity)[GameViewModel::class.java]

    private fun waitText(text: String) = rule.waitUntil(10_000) { rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(name: String) {
        val dir = File("build/capturas").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun recorridoCompleto() {
        rule.mainClock.autoAdvance = true
        waitText("Language")
        shot("0-idioma")
        rule.onNodeWithText("Español").performClick()
        waitText("¿Quién se pone en camino?")
        rule.onNodeWithText("Pícaro").performScrollTo().performClick()
        rule.onNodeWithText("Empezar").assertIsNotEnabled()
        rule.onNodeWithText("Nombre").performTextInput("Maite")
        shot("1-elegir")
        rule.onNodeWithText("Empezar").performClick()
        waitText("La Linde")
        assertEquals("el primer combate no se hace esperar", 1, model.save.value!!.game!!.fights.size)
        rule.onNodeWithText("Este teléfono no tiene Health Connect", substring = true).performScrollTo().assertIsDisplayed()
        shot("2-camino-inicio")
        rule.waitUntil(30_000) { rule.onAllNodes(hasContentDescription("Maite en camino por La Linde")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("le espera: Cuervo ladrón", substring = true).assertExists()

        model.setMadeUpHealth(true)
        rule.waitUntil(10_000) { model.save.value!!.madeUpHealth }
        repeat(6) { model.skipHours(24 * 7) }
        rule.waitUntil(20_000) { model.save.value!!.let { it.clockOffset == 6 * 7 * 24 * 3_600_000L && it.game!!.lastDate == model.today() } }
        waitText("Mientras no estabas")
        shot("3-camino")
        rule.onNodeWithText("Entendido").performScrollTo().performClick()
        waitText("Último combate")
        rule.onNodeWithText("Ver el último combate").performScrollTo()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Ver el último combate").performClick()
        for (n in 1..9) { rule.mainClock.advanceTimeBy(430); shot("c-$n") }
        rule.mainClock.advanceTimeBy(17_000)
        rule.onNodeWithContentDescription("frente a", substring = true).assertDoesNotExist()
        shot("c-fin")
        rule.mainClock.advanceTimeBy(1_000)
        shot("c-anda")
        // Un combate nuevo que gana malherido, tras beber una poción: se ve beber, llegar el enemigo y recuperarse.
        val seen = model.save.value!!.game!!.replay!!
        val hard = seen.copy(time = seen.time + 1, won = true, heroMax = 100, heroStart = 60, potion = 40, power = 100, turns = listOf(Turn(35, 20, 65), Turn(20, 0, 30)))
        model.manage { s -> s.copy(replay = hard, hpFraction = 0.45, status = HeroStatus.FIGHTING, heroId = "osario") }
        rule.waitUntil(5_000) { model.save.value!!.game!!.replay == hard }
        rule.mainClock.advanceTimeBy(300)
        for (n in 1..12) { rule.mainClock.advanceTimeBy(700); shot("r-$n") }
        rule.onNodeWithText("Se cura mientras camina.").assertExists()
        rule.mainClock.advanceTimeBy(5_000)
        rule.onNodeWithText("Se cura mientras camina.").assertDoesNotExist()
        shot("r-fin")
        rule.mainClock.autoAdvance = true
        model.manage { s -> s.copy(heroId = "zarza") }
        rule.waitUntil(5_000) { model.save.value!!.game!!.heroId == "zarza" }
        rule.onNodeWithText("Retos").assertExists()
        rule.onNodeWithText("Camina ", substring = true).performScrollTo()
        shot("4-camino-hoy")
        model.manage { s -> s.copy(bestSince = LocalDate.parse(s.lastDate).minusDays(5).toString()) }
        waitText("Lleva 5 días sin llegar más lejos")
        rule.onNodeWithText("Lleva 5 días sin llegar más lejos", substring = true).performScrollTo()
        shot("4b-atascado")

        rule.onNodeWithText("Héroe").performClick()
        rule.onNodeWithText("Evolución").performClick()
        rule.onNodeWithText("Tus stats y qué las sube").assertExists()
        for (span in listOf("Semana", "Todo")) { rule.onNodeWithText(span).performScrollTo().performClick(); rule.waitForIdle(); shot("5-evolucion-$span") }
        rule.onNodeWithText("Ver los ", substring = true).performScrollTo().performClick()
        rule.onNodeWithText("se pone en camino.", substring = true).assertExists()
        rule.onNodeWithText("Ficha").performScrollTo().performClick()
        shot("5-heroe")
        rule.onNodeWithText("Qué forjar").performScrollTo()
        rule.onNodeWithText("Audaz").performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.stance.name == "AUDAZ" }
        shot("6-heroe-abajo")

        // Con el reloj recién puesto, no entra un combate a mitad y cambia lo que lleva.
        val now = model.now()
        model.manage { s -> s.copy(lastTick = now, unknown = listOf(Item(Slot.BOTAS, 3, 40, aura = Aura.CURSED, weight = Weight.MEDIUM), Item(Slot.ARMA, 2, 20, "picaro")), appraisal = Appraisal(100.0, 20.0)) }
        // La partida cambia un momento antes que la pantalla.
        rule.waitUntil(5_000) { rule.onAllNodes(hasContentDescription("Arriesgarse con Botas extrañas de cuero")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Arriesgarse con Botas extrañas de cuero").performScrollTo()
        shot("5b-extranos")
        rule.onNodeWithContentDescription("Arriesgarse con Botas extrañas de cuero").performClick()
        rule.onNodeWithText("Ponérselo").performClick()
        waitText("Tiene una maldición y no se puede quitar")
        rule.onNodeWithText("Armas").performScrollTo()
        shot("5c-maldito")

        // La fila se desliza de lado, así que hay que traer antes a la pantalla lo que tiene debajo.
        rule.onNodeWithText("Las armas también pesan", substring = true).performScrollTo()
        rule.onNode(hasText("Metal") and isSelectable()).performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.wears == Weight.HEAVY }
        shot("5f-peso")
        model.manage { it.copy(allies = it.allies + ("bruno" to 0.0), raised = setOf("linde/0", "linde/jefe")) }
        waitText("Séquito")
        rule.onNodeWithText("Séquito").performScrollTo()
        shot("5g-sequito")
        rule.onNodeWithContentDescription("Llevar a Bruno, el caminero").performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.allyChoice == "bruno" }
        shot("5d-aliados")
        rule.onNodeWithContentDescription("Cambiar el nombre de Bruno, el caminero").performScrollTo().performClick()
        rule.onNodeWithText("Bruno, el caminero").performTextReplacement("Koldo")
        shot("5e-nombre")
        rule.onNodeWithText("Guardar").performScrollTo().performClick()
        waitText("Koldo, nivel")

        rule.onNode(hasText("Libros") and isSelectable()).assertDoesNotExist()
        rule.onNodeWithContentDescription("Ajustes").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Apuntar yo mis libros").performScrollTo().performClick()
        shot("6a-ajustes-lectura")
        rule.onNodeWithText("Esta partida solo está en este teléfono", substring = true).performScrollTo()
        shot("6a-sin-copia")
        rule.onNodeWithText("Ocultar las cifras").performScrollTo()
        shot("6a-ajustes-widgets")
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Libros") and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasText("Libros") and isSelectable()).performClick()
        rule.onNodeWithText("He terminado un libro").performClick()
        rule.onNodeWithText("Apuntarlo").assertIsNotEnabled()
        rule.onNodeWithText("Título").performTextInput("Dune")
        rule.onNodeWithText("Páginas").performTextInput("700")
        shot("6a-a-mano")
        rule.onNodeWithText("Apuntarlo").performClick()
        waitText("dentro de 3 días")
        rule.onNodeWithText("Me equivoqué, borrarlo").performScrollTo().performClick()
        shot("6a-borrar")
        rule.onNodeWithContentDescription("Borrar Dune").performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.library.books.isEmpty() }
        waitText("He terminado un libro")

        rule.onNodeWithContentDescription("Ajustes").performScrollTo().performClick()
        fakeHardcover.read = 100
        rule.onNodeWithText("Conectar con Hardcover").performScrollTo().assertIsEnabled()
        rule.onNodeWithText("Tengo una clave personal").performScrollTo().performClick()
        rule.onNodeWithText("Clave personal de Hardcover").performScrollTo().performTextInput("hc_pat_prueba")
        shot("6a-lectura")
        rule.onNodeWithText("Usar esta clave").performScrollTo().performClick()
        waitText("Conectado con Hardcover")
        rule.waitUntil(5_000) { model.save.value!!.game!!.library.since != null }
        assertEquals(0.0, model.save.value!!.game!!.library.pages, 0.0)
        waitText("Desconectar")
        // Se vino de Libros, que aparece y desaparece al conectar y desconectar: Ajustes no se mueve de donde estaba.
        rule.onNode(hasText("Libros") and isSelectable()).performClick()
        rule.onNodeWithContentDescription("Ajustes").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Apuntar yo mis libros").performScrollTo().performClick()
        rule.waitUntil(5_000) { !model.save.value!!.game!!.library.byHand }
        rule.onNodeWithText("Con Hardcover").performScrollTo()
        fun height() = rule.onNodeWithText("Con Hardcover").fetchSemanticsNode().positionInRoot.y
        val height = height()
        rule.onNodeWithText("Desconectar").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Libros") and isSelectable()).fetchSemanticsNodes().isEmpty() }
        waitText("Conectar con Hardcover")
        assertEquals("al desconectar", height, height(), 1f)
        rule.onNodeWithText("Tengo una clave personal").performScrollTo().performClick()
        rule.onNodeWithText("Clave personal de Hardcover").performScrollTo().performTextInput("hc_pat_prueba")
        rule.onNodeWithText("Usar esta clave").performScrollTo()
        val typed = height()
        rule.onNodeWithText("Usar esta clave").performClick()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText("Libros") and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("al conectar", typed, height(), 1f)
        rule.waitUntil(5_000) { model.save.value!!.game!!.library.since != null }
        rule.onNode(hasText("Libros") and isSelectable()).performClick()
        val today = model.today()
        model.manage { it.copy(library = it.library.copy(books = listOf(BookSpell("8", "Uno", today, SpellEffect.BOLT, 0.35, "ascua"), BookSpell("9", "Dos", today, SpellEffect.BOLT, 0.55, "centella"), BookSpell("5", "El nombre del viento", today, SpellEffect.HEAL, 0.05, "aliento"), BookSpell("7", "Libro de prueba", today, SpellEffect.WEAKEN, 0.1)))) }
        waitText("Eco de «Libro de prueba»")
        rule.onNodeWithContentDescription("Técnica de Libro de prueba").performScrollTo().performClick()
        waitText("Técnicas de Pícaro")
        shot("6a-tecnicas")
        rule.onNodeWithContentDescription("Hechizo de Libro de prueba").performScrollTo().performClick()
        waitText("Eco de «Libro de prueba»")
        rule.onNodeWithText("Página 100 de 320").performScrollTo().assertIsDisplayed()
        shot("6a-libros")
        rule.onNodeWithContentDescription("Fijar Centella").performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.library.chosen == listOf("centella") }
        shot("6a-hechizos")

        rule.onNodeWithText("Talentos").performClick()
        shot("6b-talentos")
        rule.onNodeWithText("Arcanista").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Tormenta, sin aprender").performScrollTo().performClick()
        rule.onNodeWithText("Marcar como meta").performScrollTo().performClick()
        waitText("Es la meta")
        shot("6c-meta")
        assertEquals("arcanista", model.save.value!!.game!!.region)
        rule.onNodeWithText("Chispa, Arcanista").assertDoesNotExist()
        rule.onNodeWithText("con unas 10 victorias", substring = true).performScrollTo()
        shot("6c-sin-ganar")
        model.manage { s -> talents.train(s, content.rules.firstTalentWins * content.rules.practicePerWin).first }
        waitText("Chispa, Arcanista")
        rule.onNodeWithText("Chispa, Arcanista").performScrollTo()
        rule.onNodeWithText("Mezcla 1").performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.activeBuild == 0 }
        rule.onNodeWithContentDescription("Chispa", substring = true).performScrollTo().performClick()
        rule.onNodeWithText("Fijar en Mezcla 1").performScrollTo().performClick()
        waitText("Quitar de Mezcla 1")
        rule.onNodeWithText("Lo que lleva al combate").performScrollTo()
        shot("6d-mezcla")
        // Un reinicio: los puntos de una zona a otra con una stat en común, y elegir de nuevo.
        val still = model.now()
        model.manage { s -> s.copy(status = HeroStatus.CAMPING, resets = 2, energy = 0.0, provisions = 0.0, lastTick = still, regions = s.regions + ("picaro" to RegionProgress(talents.pointsForLevel(6), content.regions.first { it.id == "picaro" }.talents.take(6).map { it.id })) + ("monje" to RegionProgress(80.0, listOf("monje-0")))) }
        rule.onNodeWithText("Pícaro").performScrollTo().performClick()
        waitText("Te quedan 2 reinicios")
        // El toque puede llegar antes que el cambio de arriba, y peleando no se puede reiniciar.
        waitText("Elegir de nuevo")
        rule.onNodeWithText("Elegir de nuevo").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Añadir en niveles de Monje").performScrollTo().performClick()
        waitText("Monje: 0 de 1 elegidos")
        rule.onNodeWithText("Reiniciar esta zona").performScrollTo()
        shot("6e-reinicio")
        rule.onNodeWithText("Reiniciar").performScrollTo()
        shot("6f-reinicio-abajo")
        rule.onNodeWithText("Reiniciar").performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.let { it.resets == 1 && it.regions["monje"]?.learned?.size == 2 } }
        model.manage { s -> s.copy(status = HeroStatus.FIGHTING) }

        rule.onNodeWithText("Poblado").performClick()
        shot("7-poblado")
        val people = model.engine.content.neighbors.filter { it.home in model.save.value!!.game!!.village.levels }
        model.manage { s -> s.copy(neighbors = (people.map { it.id } + "fermin").associateWith { s.neighbors[it].orEmpty() }, store = mapOf("madera" to 12.0, "mineral" to 5.0)) }
        fun open(name: String) { rule.onNodeWithContentDescription("$name, nivel", substring = true).performScrollTo().performClick(); rule.onNodeWithText("Cerrar").assertIsDisplayed() }
        open("Huerto")
        shot("7a-ficha")
        rule.onNodeWithContentDescription("Cambiar quién trabaja: huerto").performScrollTo().performClick()
        rule.onNode(hasText("Fermín", substring = true) and isSelectable()).performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.posts == mapOf("huerto" to "fermin") }
        rule.onNodeWithText("Más lino").performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.orders == mapOf("huerto" to "lino") }
        rule.onNodeWithText("De todo un poco").performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.orders.isEmpty() }
        rule.onNodeWithText("Cerrar").performClick()
        rule.onNodeWithText("Cerrar").assertDoesNotExist()
        rule.onNodeWithText("Almacén").performScrollTo()
        shot("7b-almacen")
        // Hasta descubrir la torre, la botica solo hace pociones y no hay nada que elegir.
        open("Botica")
        rule.onNodeWithText("Encargo").assertDoesNotExist()
        rule.onNodeWithText("torre", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Cerrar").performClick()
        rule.onNodeWithText("Gemas").assertDoesNotExist()
        model.manage { s -> s.copy(village = s.village.copy(levels = content.buildings.associate { it.id to 3 }), neighbors = content.neighbors.associate { it.id to s.neighbors[it.id].orEmpty() }) }
        rule.waitUntil(5_000) { model.save.value!!.game!!.neighbors.size == 13 }
        rule.onNodeWithText("Edificios").performScrollTo()
        shot("7c-edificios")
        val valley = rule.onNodeWithContentDescription("Poblado con", substring = true).performScrollTo()
        shot("7d-valle")
        // La mina está arriba a la izquierda, en la montaña.
        valley.performTouchInput { click(Offset(width * 20 / 128f, height * 44 / 190f)) }
        rule.onNodeWithText("Cambia en qué se trabaja, no cuánto.").performScrollTo()
        rule.onNodeWithText("Mineral para la forja, las flechas", substring = true).assertExists()
        shot("7e-mina")
        rule.onNodeWithText("Cerrar").performClick()
        rule.onNodeWithText("Probar con tareas a mano").performScrollTo().performClick()
        waitText("Tareas de hoy")
        val before = model.save.value!!.game!!.village
        repeat(3) { n ->
            rule.onNodeWithContentDescription("Añadir en tareas de Esencial").performScrollTo().performClick()
            waitText("${n + 1} de 3 hechas")
        }
        assertTrue("el poblado crece", model.save.value!!.game!!.village != before)
        shot("8-tareas")
        rule.onNodeWithContentDescription("Añadir en Guitarra").performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game!!.crafts["musica"] == 1.0 }
        rule.onNodeWithText("Etiquetas").performScrollTo()
        shot("8a-etiquetas")

        rule.onNodeWithText("Dejar de usar tareas").performScrollTo().performClick()

        waitText("Conectar con Urdimbre")
        val urdimbre = installUrdimbre()
        urdimbre.call("test_start", null, null)
        urdimbre.days = daysMessage(today, 3)
        rule.onNodeWithText("Conectar con Urdimbre").performScrollTo().performClick()
        waitText("¿Es el mismo código?")
        val code = urdimbre.call("test_code", null, null)!!.getString("code")!!
        rule.onNodeWithText(code.chunked(3).joinToString(" ")).performScrollTo().assertIsDisplayed()
        shot("8b-codigo")
        rule.onNodeWithText("Es el mismo, conectar").performScrollTo().performClick()
        waitText("Falta aceptarlo en Urdimbre")
        urdimbre.call("test_accept", null, null)
        waitText("Tu día en Urdimbre")
        waitText("3 de 3")
        // Las tareas de prueba de antes también decían «3 de 3»: hay que esperar a que llegue lo de Urdimbre.
        rule.waitUntil(5_000) { model.save.value!!.game!!.days.getValue(today).villageGrowth == 7.5 }
        rule.onNodeWithText("Desconectar").performScrollTo()
        shot("8c-conectado")

        rule.onNodeWithText("Crónica").performClick()
        for (page in listOf("Camino", "Evolución", "Historia")) { rule.onNode(hasText(page) and isSelectable() and (hasText("Evolución") or hasAnySibling(hasText("Evolución")))).performClick(); rule.waitForIdle(); shot("9-cronica-$page") }
        rule.onNodeWithContentDescription("Ajustes").performClick()
        shot("10-ajustes")
        for ((label, name) in listOf("Claro" to "claro", "AMOLED" to "amoled", "Tinta electrónica" to "tinta")) {
            rule.onNodeWithText("Ajustes").performScrollTo()
            rule.onNodeWithText(label).performScrollTo().performClick()
            rule.waitForIdle()
            shot("tema-$name-ajustes")
            for (tab in listOf("Camino", "Héroe", "Libros", "Poblado", "Crónica")) { rule.onNode(hasText(tab) and isSelectable()).performClick(); rule.waitForIdle(); shot("tema-$name-${tab.replace('é', 'e')}") }
            rule.onNodeWithContentDescription("Ajustes").performClick()
        }
        assertEquals("la tinta electrónica empieza quieta", Look(Theme.EINK, animations = false), chosenLook.value)
        rule.onNodeWithText("Oscuro").performScrollTo().performClick()
        assertEquals(Look(), chosenLook.value)
        rule.onNodeWithContentDescription("Letra fácil de leer").performScrollTo().performClick()
        assertEquals(Look(easyText = true), chosenLook.value)
        shot("10o-letra-facil")
        rule.onNodeWithContentDescription("Letra fácil de leer").performClick()
        assertEquals(Look(), chosenLook.value)

        rule.onNodeWithContentDescription("Efectos").performScrollTo()
        shot("10m-sonido")
        rule.onNodeWithContentDescription("Música").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        waitText("Apagado")
        assertEquals(Volume(music = 0), chosenVolume.value)
        shot("10n-sin-musica")

        rule.onNodeWithText("Vida sin datos").performScrollTo().performTextReplacement("0")
        waitText("Entre 1 y 100")
        assertEquals("fuera de lo que vale no se guarda", 50, model.save.value!!.game!!.noSleepLife)
        rule.onNodeWithText("Vida sin datos").performTextReplacement("73")
        rule.waitUntil(5_000) { model.save.value!!.game!!.noSleepLife == 73 }
        shot("10k-sin-sueno")

        fakeCloud.reset("https://casa.example/remote.php/webdav/")
        fakeNextcloud.reset()
        fakeNextcloud.pending = Int.MAX_VALUE
        rule.onNodeWithText("Dirección de tu Nextcloud").performScrollTo().performTextInput("casa.example")
        rule.onNodeWithText("Uso otro servidor WebDAV").performScrollTo()
        shot("10c-nextcloud")
        rule.onNodeWithText("Conectar con Nextcloud").performScrollTo().performClick()
        waitText("Da permiso a RPHealth")
        rule.waitForIdle()
        assertEquals("https://casa.example/login/v2/flow/xyz?x=1", shadowOf(rule.activity).nextStartedActivity.dataString)
        rule.onNodeWithText("Abrir la página otra vez").performScrollTo()
        shot("10d-permiso")
        fakeCloud.folders += listOf("Documentos", "Fotos", "Juegos").map { "https://casa.example/remote.php/webdav/$it" }
        fakeNextcloud.pending = 0
        waitText("Elige dónde se guarda")
        waitText("Documentos")
        rule.onNodeWithText("Crear una carpeta aquí").performScrollTo().performClick()
        rule.onNodeWithText("Crear y entrar").performScrollTo()
        shot("10e-carpeta")
        rule.onNodeWithText("Crear y entrar").performClick()
        waitText("Carpeta: RPHealth")
        waitText("Dentro no hay más carpetas")
        rule.onNodeWithText("Guardar aquí").performScrollTo()
        shot("10l-dentro")
        rule.onNodeWithText("Guardar aquí").performClick()
        waitText("Proponer otra")
        rule.onNodeWithText("Empezar a hacer copias").performScrollTo().assertIsNotEnabled()
        shot("10g-contrasena")
        rule.onNodeWithText("Copiar la contraseña").performScrollTo().performClick()
        assertEquals(6, rule.activity.getSystemService(ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.split(' ').size)
        rule.onNodeWithText("Escribir la mía").performScrollTo().performClick()
        rule.onNodeWithText("Contraseña de las copias").performScrollTo().performTextInput("Mi gato Lolo")
        rule.onNodeWithContentDescription("La he apuntado").performScrollTo().performClick()
        shot("10h-la-mia")
        rule.onNodeWithText("Empezar a hacer copias").performScrollTo().performClick()
        waitText("Última copia")
        rule.onNodeWithText("Cambiar de carpeta o de nombre").performScrollTo().performClick()
        waitText("Copia: partida")
        rule.onNodeWithText("Volver a la carpeta de antes").performScrollTo().performClick()
        waitText("Juegos")
        // Las carpetas van en su propia lista: hay que bajar también la pantalla.
        rule.onNodeWithText("Nombre de la copia").performScrollTo()
        rule.onNodeWithText("Juegos").performScrollTo().performClick()
        waitText("Carpeta: Juegos")
        rule.onNodeWithText("Nombre de la copia").performScrollTo().performTextReplacement("Maite")
        rule.waitUntil(5_000) { model.browsing.value.list != null }
        rule.onNodeWithText("Mover las copias aquí").performScrollTo().performClick()
        waitText("Nombre: Maite")
        assertEquals(setOf("https://casa.example/remote.php/webdav/Juegos/Maite-${java.time.LocalDate.now()}.rphealth-debug"), fakeCloud.files.keys)
        rule.onNodeWithText("Guardar ahora").performScrollTo()
        shot("10a-nube")
        rule.onNodeWithText("Copiar registro").performScrollTo()
        shot("10f-registro")
        rule.onNodeWithText("Copiar registro").performClick()

        rule.onNodeWithText("Pasos: dan energía", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Declaración de privacidad").performScrollTo().performClick()
        assertEquals(PrivacyActivity::class.java.name, shadowOf(rule.activity).nextStartedActivity.component!!.className)
        rule.onNodeWithText("Empezar de nuevo").performScrollTo().performClick()
        rule.onNodeWithText("Cancelar").performClick()
        assertEquals("Maite", model.save.value!!.game!!.heroName)
        assertEquals(0, rule.onAllNodesWithText("¿Empezar de nuevo?").fetchSemanticsNodes().size)

        // Se borra todo y vuelve desde la nube.
        rule.onNodeWithText("Empezar de nuevo").performScrollTo().performClick()
        rule.onNodeWithText("Borrar y empezar").performClick()
        waitText("¿Quién se pone en camino?")
        rule.onNodeWithText("Ya tengo una partida guardada").performScrollTo().performClick()
        model.saveToCloud()
        waitText("En tu nube hay otra copia")
        rule.onNodeWithText("Contraseña de la copia").performScrollTo().performTextInput("Mi gato Lolo")
        shot("10i-abrir")
        rule.onNodeWithText("Abrir la copia").performScrollTo().performClick()
        waitText("En tu nube hay otra partida")
        shot("10b-recuperar")
        rule.onNodeWithText("Traer la de la nube").performScrollTo().performClick()
        rule.waitUntil(5_000) { model.save.value!!.game?.heroName == "Maite" }
        assertFalse(model.save.value!!.isInFile)

        // Lo mismo con un archivo, y vuelta atrás.
        val file = File(rule.activity.cacheDir, "copia.rphealth")
        model.useForFile("Mi gato Lolo")
        model.saveTo(Uri.fromFile(file))
        rule.waitUntil(5_000) { model.file.value == FileNews.Saved && model.save.value!!.isInFile }
        model.manage { nameHero(it, "Otra") }
        rule.waitUntil(5_000) { model.save.value!!.game!!.heroName == "Otra" }
        model.openFrom(Uri.fromFile(file))
        waitText("Abrir la copia")
        model.unlockFile("no es esta")
        waitText("Esa no es la contraseña de esta copia")
        shot("10j-archivo")
        model.unlockFile("Mi gato Lolo")
        rule.waitUntil(5_000) { model.file.value is FileNews.Found }
        model.restoreFile((model.file.value as FileNews.Found).backup)
        rule.waitUntil(5_000) { model.save.value!!.game!!.heroName == "Maite" && model.canGoBack.value }
        assertTrue("viene de un archivo, así que ya tiene copia", model.save.value!!.isInFile)
        model.goBack()
        rule.waitUntil(5_000) { model.save.value!!.game!!.heroName == "Otra" }

        // Sin nube, pero con un archivo guardado, no hay nada de lo que avisar.
        model.disconnectCloud()
        rule.waitUntil(5_000) { model.cloud.value is CloudState.Off }
        rule.onNodeWithText("Guardar en un archivo").performScrollTo()
        rule.onNodeWithText("Esta partida solo está en este teléfono", substring = true).assertDoesNotExist()
    }

    /** Lo que se lee o dice el lector de pantalla y sigue en español. */
    private fun spanishLeft(): List<String> {
        val spanish = Regex("[áéíóúñÁÉÍÓÚÑ¿¡«»]|\\b(el|la|los|las|de|del|que|con|sin|una|nivel)\\b", RegexOption.IGNORE_CASE)
        val nodes = rule.onAllNodes(SemanticsMatcher("todos") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            .filter { it != "Español" && spanish.containsMatchIn(it) }
    }

    @Test
    fun aspectoStatsArmaYMeditacion() {
        cloudSecret.clear()
        waitText("Language")
        rule.onNodeWithText("Español").performClick()
        // Las pruebas comparten carpeta y puede quedar la partida de otra.
        model.restart()
        waitText("¿Quién se pone en camino?")
        rule.onNodeWithText("Heroína").performScrollTo().performClick()
        shot("h-0-elegir")
        rule.onNodeWithText("Pícara").performScrollTo().performClick()
        rule.onNodeWithText("Nombre").performTextInput("Maite")
        rule.onNodeWithText("Empezar").performClick()
        waitText("La Linde")
        fun game() = model.save.value!!.game!!
        assertEquals(Figure.HEROINE, game().figure)

        // Meditar: la escena es otra, y al terminar se dice lo hecho.
        rule.onNodeWithText("Meditar junto al fuego").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Minutos").performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        waitText("al día cuentan 45 minutos")
        rule.onNodeWithText("60 minutos").assertExists()
        rule.onNodeWithText("Tiempo libre").performScrollTo().performClick()
        rule.onNodeWithText("al día cuentan 45 minutos", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("El fuego guía la respiración").performScrollTo().performClick()
        rule.onNodeWithText("Empezar").performScrollTo()
        shot("h-1-meditar")
        rule.onNodeWithText("Empezar").performClick()
        waitText("Meditando")
        rule.onNodeWithContentDescription("Maite medita junto al fuego en La Linde").assertIsDisplayed()
        rule.onNodeWithText("Lo que llevas.").assertExists()
        shot("h-2-meditando")
        rule.onNodeWithText("Terminar").performScrollTo().performClick()
        waitText("Ha sido menos de un minuto")
        rule.onNodeWithText("Entendido").performScrollTo().performClick()

        val still = model.now() + 3_600_000
        // La ropa guardada se ve al tocar la puesta, y se puede fijar y soltar.
        val (cloth, metal) = Item(Slot.ARMADURA, 2, 12, weight = Weight.LIGHT) to Item(Slot.ARMADURA, 1, 10, weight = Weight.HEAVY)
        model.manage { it.copy(lastTick = still, gear = mapOf(Slot.ARMADURA to cloth), spare = listOf(metal)) }
        rule.onNodeWithText("Heroína").performClick()
        rule.onNodeWithText(model.engine.gearName(cloth)).performScrollTo().performClick()
        waitText("Con esto: vida")
        rule.onNodeWithText(model.engine.gearName(metal)).performScrollTo()
        rule.onAllNodesWithText("Llevar siempre esta")[1].performScrollTo()
        shot("h-2b-ropa")
        rule.onAllNodesWithText("Llevar siempre esta")[1].performClick()
        waitText("Lleva siempre lo que has elegido")
        assertEquals(metal, game().gear[Slot.ARMADURA])
        rule.onNodeWithText("La armadura la has elegido tú arriba", substring = true).assertExists()
        rule.onNodeWithText("Volver a automático").performScrollTo().performClick()
        rule.waitUntil(5_000) { game().gear[Slot.ARMADURA] == cloth }
        rule.onAllNodesWithText(model.engine.gearName(cloth))[0].performScrollTo().performClick()

        model.manage { s ->
            s.copy(xp = 5_000.0, attributePoints = Attribute.entries.associateWith { 400.0 }, lastTick = still, weapons = mapOf(
                "picaro" to Item(Slot.ARMA, 3, 20, "picaro"), "barbaro" to Item(Slot.ARMA, 2, 12, "barbaro"), "arcanista" to Item(Slot.ARMA, 1, 10, "arcanista"),
            ))
        }
        rule.onNodeWithText("Tus puntos de nivel se reparten solos.", substring = true).performScrollTo()
        shot("h-3-stats")
        val before = model.engine.stats.points(game())
        rule.onNodeWithText("Editar").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Poner un punto en Agilidad").assertDoesNotExist()
        repeat(2) { rule.onNodeWithContentDescription("Poner un punto en Fuerza").performScrollTo().performClick() }
        rule.onNodeWithContentDescription("Quitar un punto de Fuerza").performClick()
        shot("h-4-editar")
        assertEquals("hasta Listo no cambia nada", before, model.engine.stats.points(game()))
        rule.onNodeWithText("Listo").performScrollTo().performClick()
        waitText("Este es tu reparto.")
        assertEquals((before[Attribute.FUERZA] ?: 0) + 1, model.engine.stats.points(game())[Attribute.FUERZA])
        assertEquals(before.values.sum(), model.engine.stats.points(game()).values.sum())
        rule.onNodeWithText("Volver a automático").performScrollTo().performClick()
        waitText("Tus puntos de nivel se reparten solos.")
        assertEquals(before, model.engine.stats.points(game()))

        val axe = model.engine.gearName(game().weapons.getValue("barbaro"))
        rule.onNodeWithText(axe).performScrollTo().performClick()
        rule.onNodeWithText("Llevar siempre esta").performScrollTo().performClick()
        waitText("Lleva siempre la que has elegido")
        assertEquals("barbaro", game().wields)
        rule.onNodeWithText("Armas").performScrollTo()
        shot("h-5-armas")
        rule.onNodeWithText("Cambiar de personaje o de aspecto").performScrollTo()
        shot("h-6-heroe")
        rule.onNodeWithText("Volver a automático").performScrollTo().performClick()
        waitText("Automático: usa la que más conviene")
        rule.onNodeWithText("Cambiar de personaje o de aspecto").performScrollTo().performClick()
        rule.onNode(hasText("Héroe") and isSelectable() and hasAnySibling(hasText("Heroína"))).performScrollTo().performClick()
        rule.waitUntil(5_000) { game().figure == Figure.HERO }
    }

    @Test
    fun enIngles() {
        cloudSecret.clear()
        waitText("Language")
        rule.onNodeWithText("English").performClick()
        // Las pruebas comparten carpeta y puede quedar la partida de la otra.
        model.restart()
        waitText("Who is setting out?")
        assertEquals(emptyList<String>(), spanishLeft())
        rule.onNodeWithText("I already have a saved game").performScrollTo().performClick()
        waitText("Restore a game")
        assertEquals(emptyList<String>(), spanishLeft())
        rule.onNodeWithText("Start a new one").performScrollTo().performClick()
        rule.onNodeWithText("Name").performTextInput("Ana")
        shot("en-1-elegir")
        rule.onNodeWithText("Start").performClick()
        waitText("The Hedge")
        model.setMadeUpHealth(true)
        rule.waitUntil(10_000) { model.save.value!!.madeUpHealth }
        repeat(6) { model.skipHours(24 * 7) }
        rule.waitUntil(20_000) { model.save.value!!.let { it.clockOffset == 6 * 7 * 24 * 3_600_000L && it.game!!.lastDate == model.today() } }
        waitText("While you were away")
        val today = model.today()
        model.manage { s ->
            s.copy(
                heroId = "osario", region = "umbrio", raised = setOf("linde/0", "linde/jefe"),
                unknown = listOf(Item(Slot.BOTAS, 3, 40, aura = Aura.CURSED, weight = Weight.MEDIUM)), gear = s.gear + (Slot.AMULETO to Item(Slot.AMULETO, 2, 20, aura = Aura.CURSED)),
                library = s.library.copy(loose = 40.0, books = listOf(BookSpell("5", "Another book", today, SpellEffect.HEAL, 0.05, "aliento"), BookSpell("7", "Test book", today, SpellEffect.WEAKEN, 0.1))), crafts = mapOf("musica" to 9.0),
            )
        }
        model.setSampleMode(true)
        rule.waitUntil(5_000) { model.save.value!!.sampleMode && model.save.value!!.game!!.unknown.isNotEmpty() }
        for (tab in listOf("Road", "Hero", "Talents", "Books", "Village", "Log", "Settings")) {
            if (tab == "Settings") rule.onNodeWithContentDescription(tab).performClick() else if (tab != "Road") rule.onNodeWithText(tab).performClick()
            rule.waitForIdle()
            shot("en-$tab")
            assertEquals(tab, emptyList<String>(), spanishLeft())
        }
        rule.onNodeWithText("Español").performScrollTo().performClick()
        waitText("Datos de salud")
        assertEquals("sigue en Ajustes y con su partida", "Ana", model.save.value!!.game!!.heroName)
    }
}
