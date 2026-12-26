package org.sindibad.android.ui.walk

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.sindibad.android.domain.walk.WalkPerson
import org.sindibad.android.domain.walk.WalkFacing
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

private val Outline = Color(0xFF3B2414)
private val Shadow = Color(0x240C171F)

internal data class HumanRig(val name: String, val skin: Color, val sleeve: Color, val trousers: Color,
    val shoes: Color, val hip: Float, val hero: Boolean, val prop: String?) {
    companion object {
        fun hero(id: String) = if (id == "yasmina")
            HumanRig("hero-yasmina", Color(0xFFEAB38A), Color(0xFFD0507E), Color(0xFF1F6D78),
                Color(0xFFB8373A), 228f, true, "spyglass")
        else HumanRig("hero-sindbad", Color(0xFFE3A878), Color(0xFFFBF1DC), Color(0xFF35508F),
            Color(0xFF6E3A1A), 196f, true, "scroll")

        fun resident(person: WalkPerson): HumanRig {
            val robe = Color(android.graphics.Color.parseColor(person.look.robe))
            return HumanRig("npc-${person.id}", Color(android.graphics.Color.parseColor(person.look.skin)), robe,
                robe, Color(0xFF6E3A1A), 263f, false, person.look.prop)
        }
    }
}

@Composable
internal fun rememberRigArt(names: List<String>): Map<String, ImageBitmap> {
    val context = LocalContext.current.applicationContext
    return produceState<Map<String, ImageBitmap>>(emptyMap(), names) {
        value = withContext(Dispatchers.IO) {
            val files = context.assets.list("png/rig").orEmpty()
            files.filter { file -> names.any { file == "$it.png" || file == "$it-prop.png" || file == "$it-back.png" || file == "$it-side.png" || (it == "hudhud" && file == "hudhud-wing.png") } }
                .associate { file -> file.removeSuffix(".png") to context.assets.open("png/rig/$file").use {
                    requireNotNull(BitmapFactory.decodeStream(it)).asImageBitmap()
                } }
        }
    }.value
}

private fun DrawScope.bone(from: Offset, to: Offset, width: Float, color: Color) {
    drawLine(Outline, from, to, width + 3f, StrokeCap.Round)
    drawLine(color, from, to, width, StrokeCap.Round)
}

private data class Foot(val along: Float, val lift: Float)
private fun foot(cycle: Double): Foot {
    val phase = cycle - floor(cycle)
    if (phase < .60) return Foot((1 - 2 * phase / .60).toFloat(), 0f)
    val swing = (phase - .60) / .40
    val smooth = swing * swing * (3 - 2 * swing)
    return Foot((-1 + 2 * smooth).toFloat(), sin(PI * swing).toFloat())
}

/** Foot contact, alternating knees and arms, with a steady torso in the original art's viewBox. */
internal fun DrawScope.drawHumanRig(art: Map<String, ImageBitmap>, rig: HumanRig, at: Offset, height: Float,
    direction: Int, phase: Double, stride: Double, time: Double, talking: Boolean = false,
    axis: Offset = Offset(1f, 0f), calm: Boolean = false, facing: WalkFacing? = null) {
    val profileView = facing?.horizontal == true
    val rear = facing == WalkFacing.Back
    val directional = facing != null
    val suffix = when {
        profileView -> "-side"
        rear -> "-back"
        else -> ""
    }
    val core = art[rig.name + suffix] ?: art[rig.name] ?: return
    val mirrored = if (directional) facing == WalkFacing.Right else direction < 0
    val rhythm = if (calm) .48f else 1f
    val walk = stride.coerceIn(0.0, 1.0).toFloat() * rhythm
    val size = height / 300f
    val bob = ((1 - abs(sin(phase))) * -3.1 * walk + sin(time * 2.0) * 1.2 * (1 - walk) * rhythm +
        if (talking) sin(time * 5.0) * 2.2 * rhythm else 0.0).toFloat()
    val weight = (sin(phase) * 2.0 * walk).toFloat()
    val cycle = phase / (2 * PI)
    val horizontal = if (directional) (if (profileView) -1f else 0f) else abs(axis.x).coerceIn(0f, 1f)
    val vertical = when (facing) {
        WalkFacing.Front -> 1f
        WalkFacing.Back -> -1f
        WalkFacing.Left, WalkFacing.Right -> 0f
        null -> axis.y.coerceIn(-1f, 1f)
    }
    // Only the limbs move through a full stride; the feet remain attached to the ground.
    withTransform({
        translate(at.x, at.y)
        scale(size * (if (mirrored) -1f else 1f), size, Offset.Zero)
        translate(-100f, -290f)
    }) {
        drawOval(Shadow, Offset(57f, 282f), Size(86f, 12f))
        for (side in listOf(-1, 1)) {
            val step = foot(cycle + if (side == 1) .5 else 0.0)
            val spread = if (profileView) 6f else 15f
            val depth = if (profileView && side == -1) -4f else 0f
            val hip = Offset(100f + side * spread + weight, rig.hip + bob + depth)
            val ankle = Offset(100f + side * spread + step.along * (if (directional) 38f else if (rig.hero) 25f else 18f) * horizontal * walk,
                277f + depth + step.along * (if (directional) 17f else 9f) * vertical * walk - step.lift * 12f * walk)
            val knee = Offset((hip.x + ankle.x) * .5f + step.lift * (if (profileView) -7f else 5f) * walk,
                (hip.y + ankle.y) * .5f - 2 * step.lift * walk)
            val width = if (rig.hero) 20f else 11f
            bone(hip, knee, width, rig.trousers)
            bone(knee, ankle, width - 2f, rig.trousers)
            if (rig.name == "hero-sindbad") bone(ankle - Offset(0f, 8f), ankle, 17f, Color(0xFFEFE1C2))
            val shoe = Offset(ankle.x + if (profileView) -6f else if (!directional && rig.hero) -3f * direction else 0f, ankle.y + 4)
            drawOval(Outline, shoe - Offset(12f, 6f), Size(24f, 12f))
            drawOval(rig.shoes, shoe - Offset(10f, 4.5f), Size(20f, 9f))
        }

        val hands = ArrayList<Pair<Int, Offset>>(2)
        val holdingSide = if (rig.hero) (if (rear) 1 else -1) else 1
        fun arm(side: Int) {
            val hold = rig.prop != null && side == holdingSide
            val emphasis = if (talking && !hold) (.55f + .45f * sin(time * 3.9 + side).toFloat()) * rhythm else 0f
            val swing = sin(phase + if (side == 1) PI else 0.0).toFloat() * walk * if (hold) .42f else 1f
            val shoulder = Offset(100f + side * (if (profileView) 7 else 28) + weight, 138f + bob)
            val elbow = Offset(100f + side * (if (profileView) 8 else 40) + 8 * side * emphasis + 11 * swing + weight,
                164f + bob - 10 * emphasis - if (directional && !profileView) 7 * swing * vertical else 0f)
            val hand = Offset(100f + side * (if (profileView) 10 else 42) + 17 * side * emphasis + 17 * swing + weight,
                198f + bob - 32 * emphasis - 5 * abs(swing) - if (directional && !profileView) 12 * swing * vertical else 0f)
            bone(shoulder, elbow, 17f, rig.sleeve)
            bone(elbow, hand - Offset(0f, 6f), 13f, rig.sleeve)
            hands += side to hand
        }
        arm(-1)
        if (!profileView) arm(1)
        translate(weight, bob) { drawImage(core) }
        if (profileView) arm(1)
        art[rig.name + "-prop"]?.let { prop ->
            val hand = hands.first { (side, _) -> side == holdingSide }.second
            val original = if (rig.hero) Offset(60f, 196f) else Offset(136f, 200f)
            translate(hand.x - original.x, hand.y - original.y) { drawImage(prop) }
        }
        for ((side, hand) in hands) {
            drawCircle(Outline, 8f, hand)
            drawCircle(rig.skin, 6.2f, hand)
            drawCircle(rig.skin, 3.1f, hand + Offset(-side * 4f, -2f))
        }
        if (!rig.hero) {
            val syllable = if (talking) (2.0 + 3.7 * abs(sin(time * 13.0))).toFloat() else 1.4f
            val center = Offset(100f + weight, 109f + bob)
            if (talking) {
                drawOval(Outline, center - Offset(9f, syllable + 1), Size(18f, (syllable + 1) * 2))
                drawOval(Color(0xFF87382E), center - Offset(7f, syllable), Size(14f, syllable * 2))
                if (syllable > 3.5f) drawOval(Color(0xFFF4EFDE), center - Offset(5f, syllable), Size(10f, 2.4f))
            } else {
                val smile = Path().apply {
                    moveTo(center.x - 7, center.y); quadraticTo(center.x, center.y + 4, center.x + 7, center.y)
                }
                drawPath(smile, Outline, style = Stroke(2f, cap = StrokeCap.Round))
            }
        }
    }
}

/** Hoopoe wings hinge at the shoulders. Independent feet extend for landing and hopping. */
internal fun DrawScope.drawHudhudRig(art: Map<String, ImageBitmap>, ground: Offset, altitude: Float, height: Float,
    direction: Int, flight: Double, time: Double, bank: Float, hop: Double) {
    val body = art["hudhud"] ?: return
    val wing = art["hudhud-wing"] ?: return
    val unit = height / 140f
    val rise = altitude + hop.toFloat() + unit * sin(time * 2.1).toFloat() * (1 - flight.toFloat()) * 1.2f
    val wingOpen = flight.coerceIn(0.0, 1.0).toFloat()
    drawOval(Shadow.copy(alpha = .12f * (1f - .6f * wingOpen)), ground - Offset(unit * 23, unit * 4), Size(unit * 46, unit * 8))
    withTransform({
        translate(ground.x, ground.y - rise)
        scale(unit * (if (direction < 0) -1f else 1f), unit, Offset.Zero)
        rotate(bank, Offset.Zero)
        translate(-86f, -128f)
    }) {
        val flap = sin(time * 2 * PI * 5.0).toFloat()
        val tuck = 1 - wingOpen * .8f
        // Two separate wing passes make the black-and-white flight feathers visible during the upstroke.
        rotate(-12f - 36f * flap * wingOpen, Offset(83f, 78f)) {
            scale(1f, 1f + wingOpen * .9f, Offset(83f, 78f)) { drawImage(wing, alpha = .86f) }
        }
        for (i in 0..1) {
            val legX = 72f + i * 12
            val ankle = Offset(legX - 2 + if (i == 0) 2f * sin(time * 8).toFloat() else -2f * sin(time * 8).toFloat(), 106f + 21f * tuck)
            drawLine(Color(0xFF6B5A50), Offset(legX, 103f), ankle, 3.2f, StrokeCap.Round)
            drawLine(Color(0xFF6B5A50), ankle - Offset(6f, 0f), ankle + Offset(5f, 0f), 3f, StrokeCap.Round)
        }
        drawImage(body)
        rotate(33f * flap * wingOpen, Offset(78f, 78f)) {
            scale(1f + .17f * wingOpen, 1f + .75f * wingOpen * abs(flap), Offset(78f, 78f)) { drawImage(wing) }
        }
    }
}
