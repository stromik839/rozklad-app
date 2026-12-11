package rozklad.app.o

import rozklad.app.o.core.tr

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.compose.animation.togetherWith
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import rozklad.app.o.share.Exchange
import rozklad.app.o.share.Incoming
import rozklad.app.o.ui.LocalNav
import rozklad.app.o.ui.Navigator
import rozklad.app.o.ui.Screen
import rozklad.app.o.ui.editor.EditorScreen
import rozklad.app.o.ui.home.HomeScreen
import rozklad.app.o.ui.settings.AboutScreen
import rozklad.app.o.ui.settings.AppearanceScreen
import rozklad.app.o.ui.settings.BlockEditScreen
import rozklad.app.o.ui.settings.BlocksScreen
import rozklad.app.o.ui.settings.ScheduleInfoScreen
import rozklad.app.o.ui.settings.SettingsScreen
import rozklad.app.o.ui.settings.WallpaperScreen
import rozklad.app.o.ui.settings.WidgetSettingsScreen
import rozklad.app.o.ui.share.ReceiveScreen
import rozklad.app.o.ui.share.ShareScreen
import rozklad.app.o.ui.theme.RozkladTheme
import rozklad.app.o.widget.WidgetUpdater

/** Те, що прийшло й чекає рішення на екрані «Отримати». */
object Pending {
    val incoming = mutableStateOf<Incoming?>(null)
    val error = mutableStateOf<String?>(null)
}

class MainActivity : ComponentActivity() {
    private val nav = Navigator()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!rozklad.app.o.data.AppLock.enabled)
        setContent {
            val st by RozkladApp.store.settings.collectAsState()
            RozkladTheme(st) {
                val cs = MaterialTheme.colorScheme
                // системні панелі перебудовуються лише коли світлий фон став темним чи навпаки —
                // не на кожну зміну кольору (інакше при виборі акценту все вікно смикалося)
                val light = androidx.core.graphics.ColorUtils.calculateLuminance(cs.background.toArgb()) > 0.5
                LaunchedEffect(light) {
                    val bar = if (light) SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    else SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
                }
                CompositionLocalProvider(LocalNav provides nav) { Root() }
            }
        }
        // фон вікна закриває Compose — не малювати його ще раз під усім щокадру
        window.setBackgroundDrawable(null)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        rozklad.app.o.data.AppLock.onShown()
    }

    override fun onPause() {
        super.onPause()
        // із захистом у списку недавніх видно лише порожнє вікно, а не розклад
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!rozklad.app.o.data.AppLock.enabled)
    }

    override fun onStop() {
        super.onStop()
        rozklad.app.o.data.AppLock.onHidden()
        RozkladApp.store.flushSettings()
        WidgetUpdater.update(this)
        rozklad.app.o.data.AppIcon.apply(this, RozkladApp.store.settings.value)
    }

    /**
     * Лише справжні посилання на чужі файли (content://). Посилання file:// і на власне сховище застосунку
     * відкидаються: інакше чужий застосунок міг би попросити «Розклад» відкрити його ж приватні файли.
     */
    private fun safeUri(u: Uri): Uri {
        if (u.scheme != "content") throw SecurityException(tr("Такий файл відкрити не можна."))
        if (u.authority == "$packageName.files") throw SecurityException(tr("Такий файл відкрити не можна."))
        return u
    }

    /** Файл або текст, яким поділилися з «Розкладом». */
    private fun handle(i: Intent?) {
        i ?: return
        val st = RozkladApp.store.settings.value
        val r = runCatching {
            when (i.action) {
                Intent.ACTION_VIEW -> i.data?.let { Exchange.fromFile(this, safeUri(it), st) }
                Intent.ACTION_SEND -> {
                    @Suppress("DEPRECATION")
                    val uri = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    when {
                        uri != null -> Exchange.fromFile(this, safeUri(uri), st)
                        i.getStringExtra(Intent.EXTRA_TEXT) != null -> Exchange.fromText(i.getStringExtra(Intent.EXTRA_TEXT)!!, st)
                        else -> null
                    }
                }
                else -> null
            }
        }
        r.onSuccess { inc -> if (inc != null) { Pending.incoming.value = inc; nav.home(); nav.push(Screen.Receive) } }
        r.onFailure { Toast.makeText(this, it.message ?: tr("Це не розклад."), Toast.LENGTH_LONG).show() }
        setIntent(Intent())
    }

    /**
     * Замок і застосунок. Поки замкнено, застосунок навіть не складається (нічого не видно за замком).
     * Відімкнули — замок розчиняється й трохи наближається, а розклад проступає з-під нього.
     */
    @androidx.compose.runtime.Composable
    private fun Root() {
        val locked = rozklad.app.o.data.AppLock.locked.value
        // розклад під замком складається, щойно відімкнули, а замок зникає лише тоді, коли розклад уже
        // намальований (перший показ зі шпалерами займає мить — без цього під замком було б чорно)
        var drawn by remember { mutableStateOf(!locked) }
        if (locked) drawn = false
        val lock = remember { androidx.compose.animation.core.MutableTransitionState(locked) }
        lock.targetState = locked || !drawn
        val ease = androidx.compose.animation.core.FastOutSlowInEasing
        Box(Modifier.fillMaxSize()) {
            if (!locked) {
                RootApp()
                if (!drawn) LaunchedEffect(Unit) {
                    androidx.compose.runtime.withFrameNanos { }
                    androidx.compose.runtime.withFrameNanos { }
                    drawn = true
                }
            }
            androidx.compose.animation.AnimatedVisibility(lock,
                enter = androidx.compose.animation.EnterTransition.None,
                exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(300, easing = ease)) +
                    androidx.compose.animation.scaleOut(androidx.compose.animation.core.tween(360, easing = ease), targetScale = 1.08f)) {
                androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground) { Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    androidx.compose.runtime.key(rozklad.app.o.data.AppLock.shown.value) { rozklad.app.o.ui.lock.LockScreen() }
                } }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun RootApp() {
        val context = this
        val hasWall = RozkladApp.store.settings.collectAsState().value.wallpaper.file != null
        fun receive(f: () -> Incoming) {
            runCatching(f).onSuccess {
                Pending.incoming.value = it
                if (nav.current != Screen.Receive) nav.push(Screen.Receive)
            }.onFailure { Toast.makeText(context, it.message ?: tr("Це не розклад."), Toast.LENGTH_LONG).show() }
        }
        val scan = rememberLauncherForActivityResult(ScanContract()) { res ->
            res.contents?.let { text -> receive { Exchange.fromText(text, RozkladApp.store.settings.value) } }
        }
        val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) receive { Exchange.fromFile(context, uri, RozkladApp.store.settings.value) }
        }
        val zxingScan = {
            scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt(tr("Наведіть камеру на QR-код розкладу"))
                .setBeepEnabled(false).setOrientationLocked(true)
                // a long schedule makes a dense code: look harder at every frame
                .addExtra("TRY_HARDER", true))
        }
        val onScan = {
            rozklad.app.o.data.AppLock.goingAway()
            // Google's scanner first (the code of a long schedule is too dense for zxing's preview);
            // a phone without Google Play services, or a failure, gets zxing
            val gms = runCatching {
                com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(
                    this@MainActivity,
                    com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build(),
                )
            }.getOrNull()
            if (gms == null) zxingScan()
            else gms.startScan()
                .addOnSuccessListener { b -> b.rawValue?.let { text -> receive { Exchange.fromText(text, RozkladApp.store.settings.value) } } }
                .addOnFailureListener { zxingScan() }
            Unit
        }
        val onPaste = {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
            if (text.isBlank()) Toast.makeText(context, tr("Буфер обміну порожній. Скопіюйте код розкладу."), Toast.LENGTH_LONG).show()
            else receive { Exchange.fromText(text, RozkladApp.store.settings.value) }
        }
        val onFile = { rozklad.app.o.data.AppLock.goingAway(); openFile.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }

        BackHandler(enabled = nav.canBack) { nav.back() }
        // Surface задає і фон, і колір тексту за замовчуванням (без нього текст поза картками був чорним)
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground) { Box(Modifier.fillMaxSize().statusBarsPadding()) {
            // Плавний перехід між екранами: вглиб — новий заїжджає справа, назад — повертається зліва
            androidx.compose.animation.AnimatedContent(
                targetState = nav.current to nav.stack.size,
                contentKey = { it.first },
                transitionSpec = {
                    val forward = targetState.second >= initialState.second
                    val spec = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(320, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                    val fade = androidx.compose.animation.core.tween<Float>(220)
                    if (forward) {
                        (androidx.compose.animation.slideInHorizontally(spec) { it / 4 } + androidx.compose.animation.fadeIn(fade))
                            .togetherWith(androidx.compose.animation.slideOutHorizontally(spec) { -it / 8 } + androidx.compose.animation.fadeOut(fade))
                    } else {
                        (androidx.compose.animation.slideInHorizontally(spec) { -it / 8 } + androidx.compose.animation.fadeIn(fade))
                            .togetherWith(androidx.compose.animation.slideOutHorizontally(spec) { it / 4 } + androidx.compose.animation.fadeOut(fade))
                    }.apply { targetContentZIndex = if (forward) 1f else 0f }
                },
                label = "screens",
            ) { (screen, _) ->
            // свій фон у кожного екрана, щоб під час переходу вони не просвічували один крізь одного;
            // головний зі шпалерами непрозорий сам — зайвий суцільний шар під фото не малюємо
            val wall = screen == Screen.Home && hasWall
            Box(Modifier.fillMaxSize().then(if (wall) Modifier else Modifier.background(MaterialTheme.colorScheme.background))) {
            when (val s = screen) {
                Screen.Home -> HomeScreen(onScan, onPaste, onFile)
                Screen.Settings -> SettingsScreen()
                Screen.ScheduleInfo -> ScheduleInfoScreen(onScan, onPaste, onFile)
                Screen.Appearance -> AppearanceScreen()
                Screen.Wallpaper -> WallpaperScreen()
                Screen.Blocks -> BlocksScreen()
                is Screen.BlockEdit -> BlockEditScreen(s.id)
                Screen.WidgetSettings -> WidgetSettingsScreen()
                Screen.About -> AboutScreen()
                Screen.Protection -> rozklad.app.o.ui.lock.ProtectionScreen()
                Screen.Help -> rozklad.app.o.ui.settings.HelpScreen()
                Screen.Receive -> ReceiveScreen(onScan, onPaste, onFile)
                Screen.Share -> ShareScreen()
                is Screen.Editor -> EditorScreen(s.newTable)
            }
            }
            }
        } }
    }
}
