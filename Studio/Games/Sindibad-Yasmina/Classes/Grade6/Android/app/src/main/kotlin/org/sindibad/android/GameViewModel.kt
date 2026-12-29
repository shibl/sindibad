package org.sindibad.android

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.content.Topics
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.*
import org.sindibad.android.domain.art.saveArtwork
import org.sindibad.android.domain.english.*
import org.sindibad.android.domain.quest.*
import org.sindibad.android.domain.walk.LettersJob
import org.sindibad.android.domain.walk.Spot
import org.sindibad.android.domain.walk.WalkProgress
import org.sindibad.android.domain.walk.beginWorkshop
import org.sindibad.android.domain.walk.lettersIsland
import org.sindibad.android.domain.walk.workshopDrop

enum class Screen { English, Easel, ArtGallery, WordBook, Art, Atlas, Science, Home, Voyages, Sea, Music, Farm, Arabic, Math, Treasure, Review, Shop, Certificate, Lesson, Quest, Journey, Settings, Profiles, About, Globe, Isle, Story, Parents, LettersWalk }

data class AppUiState(
    val loading: Boolean = true, val store: GameStore = GameStore(),
    val screen: Screen = Screen.Home, val session: LessonSession? = null,
    /** The island quest being played (music…), kept like a lesson session; its reward once saved. */
    val quest: QuestRun? = null, val questReward: QuestReward? = null,
    val busy: Boolean = false, val error: String? = null,
    val returning: Boolean = false,
    /** The 3D island being walked (a region with a layout in content/Places), for [Screen.Isle]. */
    val isle: String? = null,
    /** Where the ship is moored on the sea: "home" or an island's id. */
    val shipAt: String = "home",
    val guidedSeaRoute: Boolean = false,
    /** A farm place the 3D farm asked the farm screen to open (consumed once). */
    val farmFocus: String? = null,
    /** The opening is making a profile for one more child on this phone. */
    val newChild: Boolean = false,
    /** A new captain is still on the first voyage, to the port of Arwad. */
    val arriving: Boolean = false,
)

class GameViewModel(private val repository: GameRepository, private val saved: SavedStateHandle) : ViewModel() {
    companion object {
        const val MAX_HISTORY = 40
        const val MAX_NAME = 20
    }
    private val json = GameRepository.json
    private val restoredSession = saved.get<String>("session")?.let {
        runCatching { json.decodeFromString<LessonSession>(it) }.getOrNull()
    }
    private val restoredQuest = saved.get<String>("quest")?.let { runCatching { json.decodeFromString<QuestRun>(it) }.getOrNull() }
        ?.takeIf { QuestBooks.has(it.island) && runCatching { it.step(QuestBooks.get(it.island)) }.isSuccess }
    private fun restoreScreen(name: String?): Screen = when (name) {
        "Curriculum", "Book" -> Screen.Sea
        else -> Screen.entries.firstOrNull { it.name == name } ?: Screen.Home
    }

    private val mutable = MutableStateFlow(AppUiState(
        screen = restoreScreen(saved.get<String>("screen")),
        session = restoredSession,
        quest = restoredQuest,
        questReward = saved.get<String>("questReward")?.let { runCatching { json.decodeFromString<QuestReward>(it) }.getOrNull() },
        isle = saved.get<String>("isle"),
        shipAt = saved.get<String>("shipAt")?.takeIf { id -> sailingIslands.any { it.id == id } } ?: "home",
        guidedSeaRoute = saved.get<Boolean>("guidedSeaRoute") ?: false,
        newChild = saved.get<Boolean>("newChild") ?: false,
    ))
    val ui = mutable.asStateFlow()
    private var loadJob: Job? = null
    init { retryLoad() }

    fun retryLoad() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            mutable.update { it.copy(loading = true, error = null) }
            try {
                repository.states.collect { store ->
                    // Nobody has played on this phone yet, and the game was just opened: straight into the opening. Back leads to the title.
                    if (store.profiles.isEmpty() && saved.get<String>("screen") == null) openStory(newChild = false)
                    mutable.update { it.copy(store = store, loading = false) }
                    val screen = mutable.value.screen
                    if (store.active == null && screen !in setOf(Screen.Home, Screen.Profiles, Screen.Story, Screen.Parents, Screen.About)) goHome()
                    if (mutable.value.session?.profileId != store.activeId) setSession(null)
                    if (mutable.value.screen == Screen.Lesson && mutable.value.session == null) goHome()
                    if (mutable.value.quest?.profileId.let { it != null && it != store.activeId }) setQuest(null)
                    if (mutable.value.screen == Screen.Quest && mutable.value.quest == null) goHome()
                    if (mutable.value.screen == Screen.Isle && mutable.value.isle == null) goHome()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                mutable.update { it.copy(loading = false, error = "تعذّر قراءة التقدّم المحفوظ. لم نحذف بياناتك. حاول مرة أخرى.") }
            }
        }
    }

    private fun transact(action: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try { action() }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.update { it.copy(error = "تعذّر حفظ التغيير. حاول مرة أخرى قبل المغادرة.") } }
            finally { mutable.update { it.copy(busy = false) } }
        }
    }
    fun dismissError() { mutable.update { it.copy(error = null) } }

    fun navigate(screen: Screen) {
        if (screen == mutable.value.screen) return
        val history = saved.get<ArrayList<String>>("history") ?: arrayListOf()
        // Bounded: the history is in the saved-state bundle, which must stay small (#15).
        saved["history"] = ArrayList((history + mutable.value.screen.name).takeLast(MAX_HISTORY))
        setScreen(screen)
    }
    private fun setScreen(screen: Screen, returning: Boolean = false) {
        saved["screen"] = screen.name
        mutable.update { it.copy(screen = screen, returning = returning) }
    }
    fun back() {
        val history = saved.get<ArrayList<String>>("history").orEmpty()
        if (history.isEmpty()) setScreen(Screen.Home, returning = true) else {
            saved["history"] = ArrayList(history.dropLast(1))
            // A name this version does not know (restored state from another build) goes home instead of crashing.
            setScreen(restoreScreen(history.last()), returning = true)
        }
    }
    /** The ship moored at an island (or "home"). */
    fun moor(id: String) { saved["shipAt"] = id; mutable.update { it.copy(shipAt = id) } }

    /** Walk an island in 3D (issue #8): island → place → quest. */
    fun openIsle(region: String) {
        saved["isle"] = region
        mutable.update { it.copy(isle = region) }
        navigate(Screen.Isle)
    }

    fun openLettersWalk() {
        // Each landing starts from the dock; trips into a lesson keep the current position.
        saved.remove<DoubleArray>("lettersAt")
        saved.remove<String>("lettersNpc")
        navigate(Screen.LettersWalk)
    }

    internal fun lettersPosition(): Spot? = saved.get<DoubleArray>("lettersAt")?.takeIf { it.size == 2 }?.let { Spot(it[0], it[1]) }
    internal fun saveLettersPosition(p: Spot) { saved["lettersAt"] = doubleArrayOf(p.x, p.y) }
    internal fun startLettersLesson(npc: String, topic: String) {
        val profile = mutable.value.store.active ?: return
        val person = lettersIsland.people.firstOrNull { it.id == npc } ?: return
        if (person.quest?.topic != topic || !lettersIsland.canTalk(person, profile.lettersWalk)) return
        saved["lettersNpc"] = npc
        startTopic(topic)
    }
    internal fun returnedLettersNpc(): String? = saved.remove<String>("lettersNpc")

    internal fun lettersJob(session: LessonSession): LettersJob? {
        // A restored lesson, review or retry may have no island navigation history.
        // Route by curriculum identity. The NPC marker is only for handing back the reward.
        if (session.topicId == "guardian-arabic") {
            val item = session.questionIds.getOrNull(session.index) ?: return null
            val source = org.sindibad.android.content.ArabicTopics.all.firstOrNull { topic ->
                topic.questions.any { it.id == item }
            } ?: return null
            return LettersJob.forTopic(source.id)
        }
        return LettersJob.forTopic(session.topicId)
    }

    internal fun placeLettersObject(runId: String, item: String, response: List<Int>) = updateSession { run ->
        if (run.id != runId || lettersJob(run) == null) run
        else run.workshopDrop(Topics.get(run.topicId, run.seed), item, response)
    }

    private fun changeLetters(change: (Profile, WalkProgress) -> Profile) = updateFarm { store, id ->
        store.updateProfile(id) { profile -> change(profile, lettersIsland.restored(profile.lettersWalk)) }
    }

    fun collectLettersPearl(index: Int) = changeLetters { profile, walk ->
        if (index !in lettersIsland.pearls.indices || index in walk.pearls) profile
        else profile.copy(pearls = profile.pearls + 1, lettersWalk = walk.copy(pearls = walk.pearls + index))
    }

    fun collectLettersFind(id: String) = changeLetters { profile, walk ->
        if (lettersIsland.finds.none { it.id == id }) profile else profile.copy(lettersWalk = walk.copy(items = walk.items + id))
    }

    fun solveLettersPuzzle(id: String) = changeLetters { profile, walk ->
        if (lettersIsland.puzzles.none { it.id == id }) profile else profile.copy(lettersWalk = walk.copy(puzzles = walk.puzzles + id))
    }

    fun openLettersChest(id: String) = changeLetters { profile, walk ->
        val chest = lettersIsland.chests.firstOrNull { it.id == id } ?: return@changeLetters profile
        if (id in walk.chests || (id == "garden-chest" && "word-bridge" !in walk.puzzles)) profile
        else profile.copy(pearls = profile.pearls + chest.pearls, lettersWalk = walk.copy(chests = walk.chests + id))
    }

    fun claimLettersQuest(person: String) = changeLetters { profile, walk ->
        val resident = lettersIsland.people.firstOrNull { it.id == person } ?: return@changeLetters profile
        val quest = resident.quest ?: return@changeLetters profile
        if (!lettersIsland.canTalk(resident, walk)) return@changeLetters profile
        if (person in walk.rewarded || (profile.topics[quest.topic]?.stars ?: 0) < 1) return@changeLetters profile
        profile.copy(pearls = profile.pearls + (quest.pearls ?: 0),
            lettersWalk = walk.copy(rewarded = walk.rewarded + person, letters = walk.letters + listOfNotNull(quest.letter)))
    }

    fun finishLettersMonument() = changeLetters { profile, walk ->
        if (lettersIsland.tokens.all { it in walk.letters }) profile.copy(lettersWalk = walk.copy(monument = true)) else profile
    }

    /** An island's own (2D) screen: the list of its places, the accessible and low-power way in. */
    fun openIslandScreen(region: String) = navigate(screenOf(region))

    /** The 3D farm's place opens on the farm screen. */
    fun openFarmPlace(place: String) {
        mutable.update { it.copy(farmFocus = place) }
        navigate(Screen.Farm)
    }
    fun farmFocused() { mutable.update { it.copy(farmFocus = null) } }

    fun goHome() { saved["history"] = arrayListOf<String>(); setScreen(Screen.Home, returning = true) }
    private fun setSession(session: LessonSession?) {
        saved["session"] = session?.let { json.encodeToString(it) }
        mutable.update { it.copy(session = session) }
    }

    private fun setQuest(run: QuestRun?, reward: QuestReward? = null) {
        saved["quest"] = run?.let { json.encodeToString(it) }
        saved["questReward"] = reward?.let { json.encodeToString(it) }
        mutable.update { it.copy(quest = run, questReward = reward) }
    }

    /** Opens an island quest; an unfinished run of the same quest resumes where it was left. */
    fun startQuest(island: String, questId: String) {
        val profile = mutable.value.store.active ?: return
        if (!QuestBooks.has(island)) return
        val book = QuestBooks.get(island)
        val quest = book.quests.firstOrNull { it.id == questId } ?: return
        val run = mutable.value.quest
        if (run == null || run.island != island || run.questId != questId || run.profileId != profile.id || run.finished) {
            setQuest(QuestRun.start(UUID.randomUUID().toString(), profile.id, island, quest, Random.nextInt(1, Int.MAX_VALUE / 64)))
        }
        // An English quest opened: its words join the word book (web: markSeen).
        if (island == org.sindibad.android.domain.english.ENGLISH && questId !in profile.englishSeen)
            updateFarm { store, id -> store.updateProfile(id) { p -> p.meetQuest(questId) } }
        navigate(Screen.Quest)
    }
    private fun updateQuest(change: (QuestRun, QuestBook) -> QuestRun) {
        val run = mutable.value.quest ?: return
        val next = change(run, QuestBooks.get(run.island))
        if (next != run) setQuest(next, mutable.value.questReward)
        if (next.finished && !run.finished) saveQuest()
    }
    fun questTap(value: String) = updateQuest { run, book -> run.tap(book, value) }
    fun questDrum(tapsMs: List<Long>) = updateQuest { run, book -> run.drum(book, tapsMs) }
    fun questUndo() = updateQuest { run, book -> run.undo(book) }
    /** «تابِع» / «فهمت!»: the next step, or the end of the quest (then saved once). */
    fun questNext() = updateQuest { run, book -> run.next(book) }
    /** Saves a finished quest (idempotent: a retry after a failed save changes nothing twice). */
    fun saveQuest() = transact {
        val run = mutable.value.quest?.takeIf { it.finished } ?: return@transact
        val book = QuestBooks.get(run.island)
        var reward: QuestReward? = null
        repository.update { store ->
            val before = store.profiles.firstOrNull { it.id == run.profileId } ?: return@update store
            if (run.id in before.completedSessions) return@update store
            val after = store.finishQuest(run, book)
            val p = after.profiles.first { it.id == run.profileId }
            reward = QuestReward(run.id, run.stars, first = !before.questDone(run.island, run.questId), pearls = p.pearls - before.pearls,
                sticker = (p.stickers - before.stickers.toSet()).firstOrNull())
            after
        }
        reward?.let { setQuest(mutable.value.quest, it) }
    }
    /** The island's helper has said hello: next time it says «back». */
    fun meetHelper(island: String) = updateFarm { store, id -> store.updateProfile(id) { p -> if (island in p.helpersMet) p else p.copy(helpersMet = p.helpersMet + island) } }

    /** A country's card opened on the atlas globe: remembered once per profile (the passport counts the Arab ones). */
    fun visitCountry(id: String) = updateFarm { store, pid -> store.updateProfile(pid) { p -> p.visit(id) } }

    fun startVoyage() {
        val store = mutable.value.store
        val profile = store.active
        when {
            store.profiles.isEmpty() -> openStory(newChild = false)
            store.profiles.size != 1 || profile == null -> navigate(Screen.Profiles)
            !profile.readyToSail -> openStory(newChild = false)
            else -> sail()
        }
    }

    fun showGuidedSeaRoute(show: Boolean) {
        saved["guidedSeaRoute"] = show
        mutable.update { it.copy(guidedSeaRoute = show) }
    }

    fun sail() {
        showGuidedSeaRoute(false)
        val previous = saved.get<ArrayList<String>>("history")?.lastOrNull()
        if (mutable.value.screen == Screen.Voyages && previous == Screen.Sea.name) back()
        else navigate(Screen.Sea)
    }

    fun chooseLanguage(language: GameLanguage) = transact {
        repository.update { it.copy(language = language) }
    }

    /** The playable opening (ui/opening/Onboarding.kt). Where it starts: [firstStoryStep]. */
    private fun openStory(newChild: Boolean) {
        saved["newChild"] = newChild
        mutable.update { it.copy(newChild = newChild) }
        navigate(Screen.Story)
    }

    /** One more child on this phone: picks a hero, a grade and a name, then sails. */
    fun newChild() = openStory(newChild = true)

    /** The first child still has the first star to win; the next children have only the sea ahead of them. */
    fun createProfile(name: String, hero: Hero, grade: Int) = transact {
        val nickname = name.trim().take(MAX_NAME)
        if (nickname.isBlank() || grade !in GRADES) return@transact
        val first = mutable.value.store.profiles.isEmpty()
        val profile = Profile(UUID.randomUUID().toString(), nickname, hero, introSeen = !first, grade = grade)
        repository.update { it.copy(activeId = profile.id, profiles = it.profiles + profile) }
        // Publish the saved profile immediately; navigation should never render a story without its hero.
        saved["newChild"] = false
        mutable.update { it.copy(store = it.store.copy(activeId = profile.id,
            profiles = it.store.profiles.filterNot { previous -> previous.id == profile.id } + profile), newChild = false) }
        setSession(null)
        setQuest(null)
        moor("home")
        if (!first) {
            goHome()
            setOut(first = true)
        }
    }

    /** Chosen or changed at sea, or asked once of a player from before grades existed: then the voyage goes on. */
    fun chooseGrade(grade: Int) = transact {
        val profile = mutable.value.store.active ?: return@transact
        if (grade !in GRADES) return@transact
        repository.update { it.updateProfile(profile.id) { child -> child.copy(grade = grade) } }
        if (profile.introSeen && mutable.value.screen == Screen.Story) {
            goHome()
            sail()
        }
    }

    /** The end of the opening. A star won there brings its five pearls, like every new star. */
    fun finishIntro(star: Boolean) = transact {
        val profile = mutable.value.store.active ?: return@transact
        if (!profile.introSeen) repository.update { it.updateProfile(profile.id) { child ->
            if (child.introSeen) child
            else child.copy(introSeen = true, firstStar = star, pearls = child.pearls + if (star) 5 else 0)
        } }
        goHome()
        setOut(first = !profile.introSeen)
    }

    private fun setOut(first: Boolean) {
        mutable.update { it.copy(arriving = first) }
        sail()
    }
    /** The ship has reached Arwad and the whole sea is seen. */
    fun arrived() { mutable.update { it.copy(arriving = false) } }

    fun switchProfile(id: String) = transact {
        val profile = mutable.value.store.profiles.firstOrNull { it.id == id } ?: return@transact
        repository.update { store -> store.copy(activeId = profile.id) }
        mutable.update { it.copy(store = it.store.copy(activeId = profile.id)) }
        setSession(null)
        setQuest(null)
        moor("home")
        goHome()
        arrived()
        if (profile.readyToSail) sail() else openStory(newChild = false)
    }
    /**
     * Farm actions are saved one after another, never dropped while a save is running: a child tapping tools
     * quickly must not lose a tap, and every action is on disk before the next (process-death safe).
     */
    private val farmSaves = Mutex()
    private fun updateFarm(change: (GameStore, String) -> GameStore) {
        val id = mutable.value.store.activeId ?: return
        viewModelScope.launch {
            try { farmSaves.withLock { repository.update { if (it.profiles.any { p -> p.id == id }) change(it, id) else it } } }
            catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { mutable.update { it.copy(error = "تعذّر حفظ التغيير. حاول مرة أخرى قبل المغادرة.") } }
        }
    }
    fun updateBarn(change: (Barn) -> Barn) = updateFarm { store, id -> store.updateProfile(id) { p -> p.copy(barn = change(p.barn)) } }
    fun farmWithBook(change: (Barn, Set<String>) -> Barn) = updateFarm { store, id -> store.updateProfile(id) { p -> p.copy(barn = change(p.barn, p.topics.keys)) } }
    fun startFarm(place: String, questId: String) = updateFarm { store, id ->
        store.updateProfile(id) { p ->
            val quest = FarmBook.book.quest(questId)
            val runId = UUID.randomUUID().toString()
            val review = LessonSession.start(runId, p, Topics.get(quest.topic), Random.nextInt()).questionIds
            p.copy(barn = p.barn.start(place, questId, runId, review, p.topics.keys))
        }
    }
    fun finishFarm(place: String) = updateFarm { store, id -> store.finishFarm(id, place) }
    fun preferences(value: Preferences) = transact {
        val id = mutable.value.store.activeId ?: return@transact
        repository.update { it.updateProfile(id) { p -> p.copy(preferences = value) } }
    }
    fun startTopic(id: String) {
        val profile = mutable.value.store.active ?: return
        val region = if (id == "review-treasure") "treasure" else id.substringBefore('-')
        if (id.startsWith("guardian-")) {
            if (!Topics.guardianReady(profile, id.removePrefix("guardian-"))) return
        } else if (islands.any { it.id == region && !it.nativeReady }) return
        val seed = Random.nextInt()
        val topic = Topics.get(id, seed)
        val session = mutable.value.session
        if (session == null || session.topicId != id || session.profileId != profile.id || session.finished) {
            setSession(LessonSession.start(UUID.randomUUID().toString(), profile, topic, seed))
        }
        navigate(Screen.Lesson)
        mutable.value.session?.let { run ->
            if (lettersJob(run) != null && run.phase == Phase.Question) setSession(run.beginWorkshop(topic))
        }
    }
    private fun updateSession(change: (LessonSession) -> LessonSession) {
        mutable.value.session?.let { setSession(change(it)) }
    }
    fun nextCard() = updateSession { run ->
        val topic = Topics.get(run.topicId, run.seed)
        val next = run.nextCard(topic)
        if (next.phase == Phase.Question && lettersJob(run) != null) next.beginWorkshop(topic) else next
    }
    fun previousCard() = updateSession { it.copy(cardIndex = (it.cardIndex - 1).coerceAtLeast(0)) }
    fun review() = updateSession { it.review() }
    fun returnToQuestion() = updateSession { it.returnToQuestion() }
    fun choose(index: Int) = updateSession { it.choose(index, Topics.get(it.topicId, it.seed)) }
    fun selectNumber(index: Int) = updateSession { it.selectNumber(index, Topics.get(it.topicId, it.seed)) }
    fun pay(coin: Int, add: Boolean) = updateSession { it.pay(coin, add, Topics.get(it.topicId, it.seed)) }
    fun clearPayment() = updateSession { if (!it.resolved && it.phase == Phase.Question) it.copy(payment = emptyList(), selection = listOf(0), lastCorrect = null) else it }
    fun submit() = updateSession {
        val topic = Topics.get(it.topicId, it.seed)
        val answer = if (it.selection.isEmpty() && it.currentQuestion(topic).number != null) listOf(0) else it.selection
        it.submit(answer, topic)
    }
    fun nextQuestion() = updateSession { it.advance() }
    fun saveResult() = transact {
        val session = mutable.value.session ?: return@transact
        repository.update { it.complete(session) }
    }
    fun bookmarkWord(word: Vocabulary) = updateFarm { store, id -> store.updateProfile(id) { p -> p.saveWord(word) } }
    /** ⭐ on a word: into the word book, or out of it again. Saved in order, never dropped. */
    fun toggleWord(word: Vocabulary) = updateFarm { store, id ->
        store.updateProfile(id) { p -> if (p.hasWord(word.en)) p.forgetWord(word.en) else p.saveWord(word) }
    }
    /** The flash cards' run of right cards: the best is kept. */
    fun cardStreak(streak: Int) = updateFarm { store, id -> store.updateProfile(id) { p -> p.cardStreak(streak) } }
    /** «مرسمي»: saves a drawing (a new one, or over the same id); refused once the profile keeps [Easel.MAX_WORKS]. */
    fun saveArtwork(id: String, data: String) = updateFarm { store, profileId ->
        store.updateProfile(profileId) { p -> p.saveArtwork(org.sindibad.android.domain.art.Artwork(id, data)) }
    }
    /** Deletes one of the child's own drawings (an easel drawing or an old 8 × 8 painting). */
    fun deleteArtwork(id: String) = updateFarm { store, profileId ->
        store.updateProfile(profileId) { p -> p.copy(artworks = p.artworks.filterNot { it.id == id }, gallery = p.gallery - id) }
    }
    fun buy(id: String) = transact {
        val profileId = mutable.value.store.activeId ?: return@transact
        repository.update { it.updateProfile(profileId) { p -> p.buyCosmetic(id) } }
    }
    fun wear(slot: String, id: String?) = transact {
        val profileId = mutable.value.store.activeId ?: return@transact
        repository.update { it.updateProfile(profileId) { p -> p.wearCosmetic(slot, id) } }
    }
}

/** The screen of an island's own (2D) page. */
fun screenOf(region: String) = when (region) {
    "arabic" -> Screen.Arabic
    "music" -> Screen.Music
    "science" -> Screen.Science
    "social" -> Screen.Atlas
    "art" -> Screen.Art
    "english" -> Screen.English
    "farm" -> Screen.Farm
    "math" -> Screen.Math
    "treasure" -> Screen.Treasure
    else -> error("Unknown island $region")
}
