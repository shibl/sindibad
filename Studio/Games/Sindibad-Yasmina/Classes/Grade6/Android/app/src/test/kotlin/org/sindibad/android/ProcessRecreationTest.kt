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
import org.sindibad.android.domain.walk.Spot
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
        runBlocking { repository.update { GameStore(activeId = "one", profiles = listOf(Profile("one", "مغامر", Hero.Sindbad, grade = 6))) } }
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

    @Test fun `the first child plays the opening and sails to sea with a star`() = runBlocking {
        repository.update { GameStore() }
        val saved = SavedStateHandle()
        val vm = model(saved)
        assertEquals(Screen.Story, vm.ui.value.screen, "a new game opens with the letter, not the title")
        vm.back()
        assertEquals(Screen.Home, vm.ui.value.screen)
        vm.chooseLanguage(GameLanguage.English)
        withTimeout(10_000) { vm.ui.first { it.store.language == GameLanguage.English && !it.busy } }
        assertEquals(Screen.Home, vm.ui.value.screen, "the title stays once the child went back to it")
        vm.startVoyage()
        assertEquals(Screen.Story, vm.ui.value.screen)
        assertEquals(StoryStep.Letter, firstStoryStep(vm.ui.value.store, vm.ui.value.newChild))
        vm.createProfile("   ", Hero.Yasmina, 3)
        vm.createProfile("نور", Hero.Yasmina, 7)
        assertTrue(vm.ui.value.store.profiles.isEmpty(), "a name and a grade from 1 to 6 are needed")
        vm.createProfile("  نور  ", Hero.Yasmina, 3)
        withTimeout(10_000) { vm.ui.first { it.store.active != null && !it.busy } }
        assertEquals("نور", vm.ui.value.store.active?.name)
        assertEquals(3, vm.ui.value.store.active?.grade)
        assertEquals(Screen.Story, vm.ui.value.screen)

        // The system closes the game before the star is won: the same child comes back to the star, not to the letter.
        val restored = model(saved.copy())
        assertEquals(Screen.Story, restored.ui.value.screen)
        assertEquals(Hero.Yasmina, restored.ui.value.store.active?.hero)
        assertFalse(restored.ui.value.store.active!!.introSeen)
        assertEquals(StoryStep.Star, firstStoryStep(restored.ui.value.store, restored.ui.value.newChild))
        restored.finishIntro(star = true)
        withTimeout(10_000) { restored.ui.first { it.screen == Screen.Sea && it.store.active?.introSeen == true && !it.busy } }
        assertEquals(1, restored.ui.value.store.active!!.totalStars)
        assertEquals(5, restored.ui.value.store.active!!.pearls)
        assertTrue(restored.ui.value.arriving, "the first voyage goes to Arwad")
        restored.arrived()
        assertFalse(restored.ui.value.arriving)
        restored.finishIntro(star = true)
        withTimeout(10_000) { restored.ui.first { !it.busy } }
        assertEquals(5, repository.states.first().active!!.pearls, "the star is paid once")
        restored.back()
        assertEquals(Screen.Home, restored.ui.value.screen)
        restored.startVoyage()
        assertEquals(Screen.Sea, restored.ui.value.screen)
        assertFalse(restored.ui.value.guidedSeaRoute)
        assertFalse(restored.ui.value.arriving, "the first voyage is made once")
    }

    @Test fun `another child on the phone picks a hero and a name and sails`() = runBlocking {
        val vm = model(SavedStateHandle())
        vm.newChild()
        assertEquals(Screen.Story, vm.ui.value.screen)
        assertEquals(StoryStep.Hero, firstStoryStep(vm.ui.value.store, vm.ui.value.newChild))
        assertEquals(listOf(StoryStep.Hero, StoryStep.Grade, StoryStep.Name), storySteps(vm.ui.value.store, vm.ui.value.newChild))
        vm.createProfile("سلمى", Hero.Yasmina, 1)
        withTimeout(10_000) { vm.ui.first { it.screen == Screen.Sea && it.store.active?.name == "سلمى" && !it.busy } }
        assertEquals(2, vm.ui.value.store.profiles.size)
        assertFalse(vm.ui.value.newChild)
        assertEquals(0, vm.ui.value.store.active!!.totalStars)
        vm.back()
        assertEquals(Screen.Home, vm.ui.value.screen)
    }

    @Test fun `a player from before grades is asked once and keeps everything`() = runBlocking {
        val old = Profile("old", "قديم", Hero.Sindbad, pearls = 40)
        repository.update { GameStore(activeId = "old", profiles = listOf(old)) }
        val vm = model(SavedStateHandle())
        assertEquals(Screen.Home, vm.ui.value.screen)
        vm.startVoyage()
        assertEquals(Screen.Story, vm.ui.value.screen)
        assertEquals(listOf(StoryStep.Grade), storySteps(vm.ui.value.store, vm.ui.value.newChild))
        assertEquals(StoryStep.Grade, firstStoryStep(vm.ui.value.store, vm.ui.value.newChild))
        vm.chooseGrade(4)
        withTimeout(10_000) { vm.ui.first { it.screen == Screen.Sea && it.store.active?.grade == 4 && !it.busy } }
        assertEquals(old.copy(grade = 4), vm.ui.value.store.active)
        assertFalse(vm.ui.value.arriving)
        vm.back()
        vm.startVoyage()
        assertEquals(Screen.Sea, vm.ui.value.screen)
    }

    @Test fun `the voyage chart returns to the sea without putting the chart in Back history`() {
        val saved = SavedStateHandle()
        val vm = model(saved)
        vm.startVoyage()
        assertEquals(Screen.Sea, vm.ui.value.screen)
        vm.showGuidedSeaRoute(true)
        vm.navigate(Screen.Settings)
        val restored = model(saved.copy())
        restored.back()
        assertTrue(restored.ui.value.guidedSeaRoute)
        restored.navigate(Screen.Voyages)
        restored.sail()
        assertEquals(Screen.Sea, restored.ui.value.screen)
        assertFalse(restored.ui.value.guidedSeaRoute)
        restored.back()
        assertEquals(Screen.Home, restored.ui.value.screen)
    }

    @Test fun `legacy book and curriculum screens return safely to sea`() {
        val saved = SavedStateHandle(mapOf(
            "screen" to "Book", "sourceBook" to "math", "sourcePage" to 15,
            "shipAt" to "religion", "curriculumRegion" to "math",
            "history" to arrayListOf(Screen.Home.name, "Curriculum"),
        ))
        val restored = model(saved)
        assertEquals(Screen.Sea, restored.ui.value.screen)
        assertEquals("home", restored.ui.value.shipAt)
        restored.back()
        assertEquals(Screen.Sea, restored.ui.value.screen)
        restored.back()
        assertEquals(Screen.Home, restored.ui.value.screen)
    }

    @Test fun `every Arabic resident opens a workshop even without a history or a resident marker`() {
        for (topic in org.sindibad.android.content.ArabicTopics.all) {
            val handle = SavedStateHandle()
            val vm = model(handle)
            vm.startTopic(topic.id)
            val run = requireNotNull(vm.ui.value.session)
            assertEquals(topic.id, vm.lettersJob(run)?.host?.quest?.topic)
            repeat(topic.cards.size) { vm.nextCard() }
            val restored = model(handle.copy())
            val resumed = requireNotNull(restored.ui.value.session)
            assertEquals(Phase.Question, resumed.phase)
            assertEquals(topic.id, restored.lettersJob(resumed)?.host?.quest?.topic)
        }
    }

    @Test fun `starting a lesson with a locked villager leaves the player on the island`() {
        val vm = model(SavedStateHandle())
        vm.navigate(Screen.Sea)
        vm.openLettersWalk()
        val locked = org.sindibad.android.domain.walk.lettersIsland.people.single { it.id == "bookseller" }
        vm.startLettersLesson(locked.id, requireNotNull(locked.quest).topic)
        assertEquals(Screen.LettersWalk, vm.ui.value.screen)
        assertNull(vm.ui.value.session)
        assertNull(vm.returnedLettersNpc())
    }

    @Test fun `a trip to the theatre restores its page and returns to its speaker exactly once`() {
        val handle = SavedStateHandle()
        val vm = model(handle)
        vm.navigate(Screen.Sea)
        vm.openLettersWalk()
        val storyteller = org.sindibad.android.domain.walk.lettersIsland.people.single { it.id == "storyteller" }
        val topic = org.sindibad.android.content.ArabicTopics.get(requireNotNull(storyteller.quest).topic)
        vm.startLettersLesson(storyteller.id, topic.id)
        val preview = requireNotNull(vm.ui.value.session)
        assertEquals(Phase.Learn, preview.phase)
        val first = preview.currentQuestion(topic)
        vm.placeLettersObject(preview.id, first.id, first.answer)
        assertEquals(preview, vm.ui.value.session)
        repeat(topic.cards.size) { vm.nextCard() }
        val run = requireNotNull(vm.ui.value.session)
        assertEquals(Phase.Question, run.phase)
        assertEquals("storyteller", vm.lettersJob(run)?.resident)
        val task = run.currentQuestion(topic)
        vm.placeLettersObject(run.id, task.id, task.answer)
        val restored = model(handle.copy())
        val copy = requireNotNull(restored.ui.value.session)
        assertEquals(1, copy.index)
        assertEquals(1, copy.correct)
        assertEquals("storyteller", restored.lettersJob(copy)?.resident)
        restored.placeLettersObject("another-session", copy.questionIds[1], copy.currentQuestion(topic).answer)
        assertEquals(copy, restored.ui.value.session)
        restored.back()
        assertEquals(Screen.LettersWalk, restored.ui.value.screen)
        assertEquals("storyteller", restored.returnedLettersNpc())
        assertNull(restored.returnedLettersNpc())
    }

    @Test fun `walking position survives recreation but resets on the next landing`() {
        val saved = SavedStateHandle()
        val vm = model(saved)
        vm.navigate(Screen.Sea)
        vm.openLettersWalk()
        val square = Spot(13.0, 18.0)
        vm.saveLettersPosition(square)
        vm.startLettersLesson("storyteller", "arabic-mubtada-khabar")
        val restored = model(saved.copy())
        assertEquals(Screen.Lesson, restored.ui.value.screen)
        restored.back()
        assertEquals(Screen.LettersWalk, restored.ui.value.screen)
        assertEquals(square, restored.lettersPosition())
        assertEquals("storyteller", restored.returnedLettersNpc())
        assertNull(restored.returnedLettersNpc())
        restored.back()
        assertEquals(Screen.Sea, restored.ui.value.screen)
        restored.openLettersWalk()
        assertNull(restored.lettersPosition())
    }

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
