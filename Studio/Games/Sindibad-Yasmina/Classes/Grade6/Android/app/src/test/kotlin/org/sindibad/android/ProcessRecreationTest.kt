package org.sindibad.android

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.*
import org.sindibad.android.domain.quest.StepMachine
import java.io.File

/**
 * Release readiness (#15): what a rotation, or the system killing the app in the background ("Don't keep
 * activities"), gives back. The view model keeps the screen, the back history, the lesson session and the island
 * quest in its SavedStateHandle; a new view model built from the same saved values must show the same thing, and
 * stale or damaged saved values must fall back home rather than crash.
 */
class ProcessRecreationTest {
    @TempDir lateinit var dir: File
    private lateinit var scope: CoroutineScope
    private lateinit var repository: GameRepository

    @OptIn(ExperimentalCoroutinesApi::class)
    @BeforeEach fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        repository = GameRepository(PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(dir, "game.preferences_pb") }))
        runBlocking { repository.update { GameStore(activeId = "one", profiles = listOf(Profile("one", "مغامر", Hero.Sindbad))) } }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @AfterEach fun tearDown() {
        runBlocking { scope.coroutineContext[Job]!!.cancelAndJoin() }
        Dispatchers.resetMain()
    }

    private fun model(saved: SavedStateHandle) = GameViewModel(repository, saved).also { vm ->
        runBlocking { withTimeout(10_000) { vm.ui.first { !it.loading } } }
    }

    /** What Android keeps across process death: a copy of the handle's values. */
    private fun SavedStateHandle.copy() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    @Test fun `screen, history and an unfinished quest survive process death`() {
        val saved = SavedStateHandle()
        val vm = model(saved)
        vm.navigate(Screen.Sea)
        vm.openIsle("music")
        vm.openIslandScreen("music")
        vm.startQuest("music", "scale")
        val book = QuestBooks.get("music")
        repeat(2) {
            val run = vm.ui.value.quest!!
            StepMachine.expected(run.step(book), run.state)?.let(vm::questTap) ?: vm.questNext()
        }
        val before = vm.ui.value
        assertEquals(Screen.Quest, before.screen)

        val restored = model(saved.copy())
        val after = restored.ui.value
        assertEquals(Screen.Quest, after.screen)
        assertEquals(before.quest, after.quest, "the quest resumes at the same step and state")
        assertEquals("music", after.isle)
        restored.back(); assertEquals(Screen.Music, restored.ui.value.screen)
        restored.back(); assertEquals(Screen.Isle, restored.ui.value.screen)
        restored.back(); assertEquals(Screen.Sea, restored.ui.value.screen)
        restored.back(); assertEquals(Screen.Home, restored.ui.value.screen)
    }

    @Test fun `a lesson session survives process death`() {
        val saved = SavedStateHandle()
        val vm = model(saved)
        vm.startTopic(org.sindibad.android.content.MathTopics.all.first().id)
        vm.nextCard()
        val session = vm.ui.value.session!!
        val restored = model(saved.copy())
        assertEquals(Screen.Lesson, restored.ui.value.screen)
        assertEquals(session, restored.ui.value.session)
    }

    @Test fun `damaged or stale saved state falls back home instead of crashing`() {
        val saved = SavedStateHandle(mapOf(
            "screen" to "NoSuchScreen", "history" to arrayListOf("Gone", "Music"),
            "quest" to "{not json", "session" to "{\"also\": \"broken\"}", "questReward" to "?",
        ))
        val vm = model(saved)
        assertEquals(Screen.Home, vm.ui.value.screen)
        assertNull(vm.ui.value.quest)
        assertNull(vm.ui.value.session)
        vm.back(); assertEquals(Screen.Music, vm.ui.value.screen)
        vm.back(); assertEquals(Screen.Home, vm.ui.value.screen, "an unknown screen name in the history goes home")
        // A quest screen whose quest is gone, or an island screen without its island, goes home once loaded.
        assertEquals(Screen.Home, model(SavedStateHandle(mapOf("screen" to "Quest"))).ui.value.screen)
        assertEquals(Screen.Home, model(SavedStateHandle(mapOf("screen" to "Isle"))).ui.value.screen)
        assertEquals(Screen.Home, model(SavedStateHandle(mapOf("screen" to "Lesson"))).ui.value.screen)
    }

    @Test fun `the back history kept in saved state is bounded`() {
        val saved = SavedStateHandle()
        val vm = model(saved)
        repeat(500) { vm.navigate(if (it % 2 == 0) Screen.Sea else Screen.Music) }
        assertEquals(GameViewModel.MAX_HISTORY, saved.get<ArrayList<String>>("history")!!.size)
    }
}
