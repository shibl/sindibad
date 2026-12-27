package org.sindibad.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.sindibad.android.domain.GameLanguage
import org.sindibad.android.ui.opening.LocalWebLanguage
import org.sindibad.android.ui.opening.wc

@Composable
internal fun About() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        PaperCard(Modifier.fillMaxWidth()) {
            Text(wc("رحلات سندباد وياسمينة", "The Journeys of Sindbad & Yasmina"),
                style = MaterialTheme.typography.headlineSmall)
            Text(wc(
                "أبحر مع سندباد وياسمينة بين تسع جزر، وحوّل دروس الصف السادس إلى مغامرات قصيرة مستوحاة من المنهاج السوري.",
                "Sail to nine islands with Sindbad and Yasmina. Each stop turns a Grade 6 lesson from the Syrian curriculum into a short adventure.",
            ))
            InfoHeading(wc("هدفنا", "Our goal"))
            Text(wc(
                "أن يجرّب الطفل ما يتعلّمه. ففي السوق يحسب ثمن مشترياته، وفي جزيرة الحروف يساعد أهل الجزيرة في حلّ ألغاز الكلمات.",
                "We want children to put what they learn to use. They work out prices at the market and solve word puzzles for the people of Letters Island.",
            ))
            InfoHeading(wc("رسالتنا", "Our mission"))
            Text(wc(
                "أن نجعل التعلّم باللعب متاحاً لكل طفل، حتى دون إنترنت. يستطيع أن يخطئ ويعيد المحاولة على مهل، ثم يعود إلى رحلته من حيث توقّف.",
                "Every child deserves a chance to learn through play, even offline. Children can make mistakes, try again at their own pace and come back to their journey whenever they like.",
            ))
            PolicyButton("privacy", wc("سياسة الخصوصية", "Privacy Policy")) { Privacy() }
            PolicyButton("terms", wc("شروط الاستخدام", "Terms of Use")) { Terms() }
        }
    }
}

@Composable
private fun InfoHeading(label: String) {
    Text(label, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = Sea)
}

// Only a deliberate tap on the online copy leaves the offline reader.
// No profile, identifier or game state is included in the fixed public URL.
@Composable
private fun PolicyButton(page: String, title: String, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val browser = LocalUriHandler.current
    val language = if (LocalWebLanguage.current == GameLanguage.English) "en" else "ar"
    val url = "https://sindiyasmina.sindibad.studio/$page.html#$language"
    MotionOutlinedButton({ open = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(title) }
    GameAlert(shown = open, onDismissRequest = { open = false },
        title = { Text(title) },
        text = {
            var unavailable by remember { mutableStateOf(false) }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(wc("آخر تحديث في ٢٧ كانون الأول ٢٠٢٦", "Updated 27 December 2026"), style = MaterialTheme.typography.bodySmall)
                content()
                InfoHeading(wc("تواصل معنا", "Contact us"))
                Text(wc("استوديوهات سندباد", "Sindibad Studios"))
                SelectionContainer { Text("bassamabughazaleh98@gmail.com") }
                if (unavailable) {
                    Text(wc("تعذّر فتح المتصفّح. يمكنك نسخ الرابط.", "No browser available. You can copy the link."))
                    SelectionContainer { Text(url) }
                } else {
                    MotionOutlinedButton({
                        try { browser.openUri(url) }
                        catch (_: IllegalArgumentException) { unavailable = true }
                        catch (_: SecurityException) { unavailable = true }
                    }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(wc("فتح الموقع في المتصفّح", "Open in browser"))
                    }
                }
            }
        },
        confirmButton = { MotionTextButton({ open = false }) { Text(wc("إغلاق", "Close")) } },
    )
}

@Composable
private fun Privacy() {
    Text(wc(
        "تعمل لعبة «رحلات سندباد وياسمينة» على أندرويد دون إنترنت. لا نجمع بيانات اللاعبين من التطبيق ولا نرسلها إلى خوادمنا أو نشاركها مع أي طرف آخر.",
        "The Journeys of Sindbad & Yasmina works offline on Android. We do not collect player data from the app, send it to our servers or share it with anyone.",
    ))
    InfoHeading(wc("ماذا يحفظ التطبيق؟", "What stays on the device?"))
    Text(wc(
        "يحفظ التطبيق في مساحته الخاصة على الجهاز اسم اللاعب المستعار وشخصيته وإعداداته وتقدّمه وإجاباته التي تحتاج إلى مراجعة ومكافآته وكلماته ورسوماته. يستخدمها لاستئناف الرحلة وتخصيص المراجعة. لا يوجد حساب على الإنترنت. اختَر اسماً مستعاراً ولا تُدخل معلومات شخصية. قد يرى من يستخدم الجهاز نفسه ملفات اللاعبين.",
        "The app uses its private storage on this device to keep a nickname, character, settings, progress, missed questions, rewards, vocabulary and drawings. These let players resume a journey and review lessons. There is no online account. Choose a nickname and leave out personal details. Other people using the same device may see player profiles.",
    ))
    InfoHeading(wc("خصوصية الأطفال", "Children’s privacy"))
    Text(wc(
        "لا إعلانات ولا تتبّع ولا تحليلات ولا محادثات أو مشتريات داخل التطبيق. لا يطلب التطبيق الموقع أو الكاميرا أو الميكروفون أو جهات الاتصال. يمكنه تشغيل الاهتزاز وقراءة نصوص الدروس بصوت إنجليزي مثبّت على الجهاز يعمل دون إنترنت. لا يسجّل صوت الطفل.",
        "There are no ads, trackers, analytics, chats or in-app purchases. The app does not request location, camera, microphone or contacts access. It can vibrate and use an installed offline English voice to read lesson text. It never records a child’s voice.",
    ))
    InfoHeading(wc("مدة الحفظ والحذف", "Keeping and deleting saves"))
    Text(wc(
        "تبقى الملفات على الجهاز دون مزامنة أو نسخ احتياطي سحابي. لحذفها كلها، افتح إعدادات أندرويد ثم التطبيقات ثم رحلات سندباد وياسمينة ثم التخزين واختر «محو البيانات»، أو أزِل التطبيق. لا نملك نسخة لاسترجاعها بعد الحذف أو فقدان الجهاز.",
        "Saves stay on the device without sync or cloud backup. To erase every profile, open Android Settings → Apps → The Journeys of Sindbad & Yasmina → Storage → Clear data, or uninstall the app. We have no copy to restore if the device or its data is lost.",
    ))
    InfoHeading(wc("الموقع والبريد الإلكتروني", "Website and email"))
    Text(wc(
        "فتح صفحاتنا في المتصفّح اختياري. قد تعالج خدمات الاستضافة والحماية عنوان الإنترنت وبيانات المتصفّح لتقديم الصفحات وحمايتها. لا يرسل التطبيق ملفات اللعب عند فتح الروابط. إذا راسلتنا نستخدم عنوانك ورسالتك للردّ على طلبك. يُرجى أن يراسلنا شخص بالغ دون إرسال معلومات عن الطفل.",
        "Visiting our pages in a browser is optional. Hosting and security providers may process an IP address and browser details to serve and protect the pages. Opening a link does not send game saves. If you email us, we use your address and message to respond. Please have an adult contact us without including personal details about a child.",
    ))
}

@Composable
private fun Terms() {
    Text(wc(
        "«رحلات سندباد وياسمينة» لعبة تعليمية مجانية. يمكن للأطفال والعائلات والمعلّمين استخدامها للتعلّم في المنزل أو الصف. نرجو من وليّ الأمر مراجعة هذه الشروط مع الطفل.",
        "The Journeys of Sindbad & Yasmina is a free educational game for children, families and teachers at home or in class. Please have a parent or guardian read these terms with the child.",
    ))
    InfoHeading(wc("التعلّم واللعب", "Learning through play"))
    Text(wc(
        "الأنشطة مستوحاة من المنهاج السوري للصف السادس وتساعد على التمرين والمراجعة. قد تتغيّر الأسئلة أو تُصحَّح خلال الفترة التجريبية. النجوم والشهادات للتشجيع ولا تُعدّ درجات أو شهادات مدرسية رسمية. لا قيمة نقدية للمكافآت.",
        "The activities are inspired by Syria’s Grade 6 curriculum and support practice and review. We may revise questions during testing. Stars and certificates encourage practice and have no official academic standing. Rewards have no cash value.",
    ))
    InfoHeading(wc("ملفّ اللاعب", "Player profiles"))
    Text(wc(
        "استخدم اسماً مستعاراً واحترم ملفات الآخرين على الجهاز المشترك. لا يحتاج تطبيق أندرويد إلى حساب أو اتصال بالإنترنت. يُحفظ التقدّم على الجهاز فقط، وقد تفقده إذا غيّرت جهازك أو محوت بيانات التطبيق أو أزلته.",
        "Use a nickname and respect other profiles on a shared device. The Android app needs no account or internet connection. Progress stays on that device. Switching devices, clearing app data or uninstalling can cost you your progress.",
    ))
    InfoHeading(wc("المحتوى والتحديثات", "Content and updates"))
    Text(wc(
        "احترم حقوق أصحاب النصوص والرسوم والأصوات والتراخيص المرفقة بها. تبقى الحقوق التي يمنحها لك القانون أو أي ترخيص سارٍ محفوظة. ننشر أي تعديل لهذه الشروط هنا مع تاريخ التحديث.",
        "Respect the rights and licences that apply to the text, artwork and audio. These terms do not limit any rights you have under law or applicable licences. Any changes to these terms will appear here with an updated date.",
    ))
}
