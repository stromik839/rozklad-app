package rozklad.app.o.ui.lock

import rozklad.app.o.core.tr

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rozklad.app.o.data.AppLock
import rozklad.app.o.ui.components.Group
import rozklad.app.o.ui.components.Hint
import rozklad.app.o.ui.components.RadioRow
import rozklad.app.o.ui.components.SwitchRow
import rozklad.app.o.ui.settings.Page

private fun secretName(pin: Boolean) = if (pin) tr("PIN-код") else tr("пароль")

/** Поле для PIN-коду чи пароля: крапки замість символів, своя клавіатура. */
@Composable
private fun SecretField(value: String, pin: Boolean, label: String, enabled: Boolean = true, error: Boolean = false,
                        focus: FocusRequester? = null, onDone: () -> Unit = {}, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, { v -> onChange(if (pin) v.filter { it.isDigit() }.take(12) else v.take(64)) },
        Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier),
        enabled = enabled, singleLine = true, isError = error, label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = if (pin) KeyboardType.NumberPassword else KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

/** Екран замка поверх усього застосунку. */
@Composable
fun LockScreen() {
    val c = AppLock.conf.value ?: return
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableIntStateOf(AppLock.waitSec()) }
    var forgot by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val scope2 = rememberCoroutineScope()
    // поле PIN — у фокус і клавіатуру показати (після вікна відбитка вікно спершу має повернути собі фокус)
    fun typeHere() { scope2.launch { delay(250); runCatching { focus.requestFocus(); keyboard?.show() } } }
    val bio = c.bio && AppLock.biometricAvailable(context)
    // закрили вікно відбитка («Ввести PIN-код» чи «Назад») — одразу поле з клавіатурою
    fun askBio() { if (activity != null) AppLock.askBiometric(activity, tr("Відкрити «Розклад»"), tr("Ввести %1", secretName(c.pin)),
        onCancel = { typeHere() }) { AppLock.unlock() } }
    fun submit() {
        if (busy || text.isEmpty() || wait > 0) return
        busy = true
        val pw = text.toCharArray()
        scope.launch {
            val ok = withContext(Dispatchers.Default) { AppLock.check(pw) }
            pw.fill(' ')
            busy = false
            if (ok) AppLock.unlock() else {
                text = ""; err = true; wait = AppLock.waitSec()
                // поле лишається в фокусі з клавіатурою — одразу вводити ще раз
                if (wait == 0) typeHere()
            }
        }
    }
    LaunchedEffect(wait) {
        if (wait > 0) { delay(1000); wait = AppLock.waitSec(); if (wait == 0) typeHere() }
    }
    LaunchedEffect(Unit) { if (bio) askBio() else typeHere() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(48.dp))
            Icon(Icons.Filled.Lock, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Text(tr("Розклад"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            SecretField(text, c.pin, if (c.pin) tr("PIN-код") else tr("Пароль"), enabled = wait == 0, error = err,
                focus = focus, onDone = { submit() }) { text = it; err = false }
            when {
                wait > 0 -> Text(tr("Забагато спроб. Зачекайте %1 с", wait), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                err -> Text(if (c.pin) tr("Неправильний PIN-код") else tr("Неправильний пароль"), color = MaterialTheme.colorScheme.error)
            }
            Button({ submit() }, Modifier.fillMaxWidth(), enabled = text.isNotEmpty() && wait == 0 && !busy) { Text(tr("Відкрити")) }
            if (bio) OutlinedButton({ askBio() }, Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Fingerprint, null); Spacer(Modifier.size(8.dp)); Text(tr("Відбиток пальця"))
            }
            TextButton({ forgot = true }) { Text(if (c.pin) tr("Забули PIN-код?") else tr("Забули пароль?")) }
        }
    }
    if (forgot) AlertDialog(
        onDismissRequest = { forgot = false },
        title = { Text(tr("Почати наново?")) },
        text = { Text(tr("Без %1 відкрити застосунок не можна. Можна почати наново: розклад, налаштування, фото й захист буде видалено з цього телефона. Розклад потім можна отримати знову за QR-кодом чи файлом.", secretName(c.pin))) },
        confirmButton = { TextButton({
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
        }) { Text(tr("Видалити все"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ forgot = false }) { Text(tr("Скасувати")) } },
    )
}

/** Діалог: новий PIN-код чи пароль двічі (і поточний, якщо треба). [done] отримує новий. */
@Composable
private fun NewSecretDialog(pin: Boolean, askOld: Boolean, onDismiss: () -> Unit, done: () -> Unit) {
    val scope = rememberCoroutineScope()
    val oldPin = AppLock.conf.value?.pin ?: pin
    var old by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val min = if (pin) 4 else 6
    fun go() {
        if (busy) return
        when {
            a.length < min -> { msg = if (pin) tr("PIN-код — щонайменше %1 цифри", min) else tr("Пароль — щонайменше %1 символів", min); return }
            a != b -> { msg = tr("Не збігається. Введіть однаково двічі."); return }
        }
        busy = true
        scope.launch {
            val ok = !askOld || withContext(Dispatchers.Default) { AppLock.check(old.toCharArray()) }
            if (ok) withContext(Dispatchers.Default) { AppLock.setSecret(a.toCharArray(), pin) }
            busy = false
            if (ok) done() else { old = ""; msg = AppLock.waitSec().let { w -> if (w > 0) tr("Забагато спроб. Зачекайте %1 с", w) else tr("Поточний %1 неправильний", secretName(oldPin)) } }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (pin) tr("Новий PIN-код") else tr("Новий пароль")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (askOld) SecretField(old, oldPin, if (oldPin) tr("Поточний PIN-код") else tr("Поточний пароль")) { old = it; msg = null }
                SecretField(a, pin, if (pin) tr("PIN-код") else tr("Пароль")) { a = it; msg = null }
                SecretField(b, pin, tr("Ще раз"), onDone = { go() }) { b = it; msg = null }
                msg?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ go() }, enabled = !busy) { Text(tr("Зберегти")) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("Скасувати")) } },
    )
}

/** Діалог: підтвердити поточним PIN-кодом чи паролем. */
@Composable
private fun ConfirmSecretDialog(title: String, onDismiss: () -> Unit, done: () -> Unit) {
    val c = AppLock.conf.value ?: return
    val scope = rememberCoroutineScope()
    var t by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun go() {
        if (busy || t.isEmpty()) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { AppLock.check(t.toCharArray()) }
            busy = false
            if (ok) done() else { t = ""; msg = AppLock.waitSec().let { w -> if (w > 0) tr("Забагато спроб. Зачекайте %1 с", w) else if (c.pin) tr("Неправильний PIN-код") else tr("Неправильний пароль") } }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecretField(t, c.pin, if (c.pin) tr("Поточний PIN-код") else tr("Поточний пароль"), onDone = { go() }) { t = it; msg = null }
                msg?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton({ go() }, enabled = !busy) { Text(tr("Підтвердити")) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("Скасувати")) } },
    )
}

/** Налаштування → «Захист». */
@Composable
fun ProtectionScreen() {
    val context = LocalContext.current
    val activity = context as? Activity
    val c = AppLock.conf.value
    var newPin by remember { mutableStateOf<Boolean?>(null) }
    var change by remember { mutableStateOf<Boolean?>(null) }
    var off by remember { mutableStateOf(false) }
    val bioHere = remember { AppLock.biometricAvailable(context) }
    Page(tr("Захист")) {
        if (c == null) {
            Group(tr("Вхід за PIN-кодом чи паролем")) {
                Hint(tr("Застосунок попросить PIN-код або пароль, перш ніж показати розклад, нотатки й таблиці. Можна відкривати й відбитком пальця."))
                Button({ newPin = true }, Modifier.fillMaxWidth()) { Text(tr("Поставити PIN-код")) }
                OutlinedButton({ newPin = false }, Modifier.fillMaxWidth()) { Text(tr("Поставити пароль")) }
            }
            Hint(tr("Віджет на робочому столі й далі показує розклад — для того він і є."))
        } else {
            Group(tr("Увімкнено")) {
                Text(if (c.pin) tr("Вхід за PIN-кодом") else tr("Вхід за паролем"), style = MaterialTheme.typography.bodyLarge)
                if (bioHere) SwitchRow(tr("Відбиток пальця"), c.bio, tr("Відкривати відбитком, PIN-код чи пароль — запасний")) { on ->
                    if (!on) AppLock.update { it.copy(bio = false) }
                    else if (activity != null) AppLock.askBiometric(activity, tr("Підтвердьте відбиток"), tr("Скасувати")) {
                        AppLock.update { it.copy(bio = true) }
                    }
                } else Hint(tr("Відбиток пальця можна буде вмикати тут, коли він налаштований у телефоні (Android 10 і новіші)."))
            }
            Group(tr("Коли блокувати")) {
                listOf(0 to tr("Одразу, щойно вийти з застосунку"), 60 to tr("Через 1 хвилину"), 300 to tr("Через 5 хвилин"),
                    -1 to tr("Лише після перезапуску")).forEach { (v, t) ->
                    RadioRow(t, c.after, v) { x -> AppLock.update { it.copy(after = x) } }
                }
            }
            Group(tr("Змінити")) {
                OutlinedButton({ change = true }, Modifier.fillMaxWidth()) { Text(tr("Новий PIN-код")) }
                OutlinedButton({ change = false }, Modifier.fillMaxWidth()) { Text(tr("Новий пароль")) }
                TextButton({ off = true }) { Text(tr("Вимкнути захист"), color = MaterialTheme.colorScheme.error) }
            }
            Hint(tr("Віджет на робочому столі й далі показує розклад — для того він і є."))
        }
    }
    newPin?.let { pin ->
        NewSecretDialog(pin, askOld = false, onDismiss = { newPin = null }) {
            newPin = null
            Toast.makeText(context, tr("Захист увімкнено"), Toast.LENGTH_SHORT).show()
        }
    }
    change?.let { pin ->
        NewSecretDialog(pin, askOld = true, onDismiss = { change = null }) {
            change = null
            Toast.makeText(context, tr("Збережено"), Toast.LENGTH_SHORT).show()
        }
    }
    if (off) ConfirmSecretDialog(tr("Вимкнути захист?"), onDismiss = { off = false }) {
        off = false
        AppLock.disable()
        Toast.makeText(context, tr("Захист вимкнено"), Toast.LENGTH_SHORT).show()
    }
}
