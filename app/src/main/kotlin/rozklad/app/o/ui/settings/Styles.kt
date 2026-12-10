package rozklad.app.o.ui.settings

import rozklad.app.o.core.tr

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import rozklad.app.o.RozkladApp
import rozklad.app.o.data.AppSettings
import rozklad.app.o.data.SavedStyle
import rozklad.app.o.data.toStyle
import rozklad.app.o.data.withStyle
import rozklad.app.o.ui.components.Group
import rozklad.app.o.ui.components.Hint

/** Чи поточний вигляд збігається зі стилем (тоді біля нього галочка). */
private fun AppSettings.matches(t: SavedStyle): Boolean = toStyle(t.id, t.name) == t

private fun styleSummary(t: SavedStyle): String = buildList {
    add(t.themeMode.title.substringBefore(" ("))
    add(if (t.layout == "pages") tr("сторінками") else tr("списком"))
    if (t.wallpaper.file != null) add(tr("шпалери"))
}.joinToString(" · ")

/**
 * Збережені стилі: кілька готових виглядів (шпалери, кольори, розстановка блоків, сторінки чи список)
 * і перемикання між ними одним дотиком. Вміст блоків (нотатки, чек-листи, фото) від стилю не залежить.
 */
@Composable
fun StylesGroup(st: AppSettings) {
    val context = LocalContext.current
    var naming by remember { mutableStateOf<SavedStyle?>(null) }   // новий або перейменування
    var deleting by remember { mutableStateOf<SavedStyle?>(null) }
    Group(tr("Стилі")) {
        if (st.styles.isEmpty()) Hint(tr("Налаштуйте вигляд як подобається (шпалери, кольори, блоки, сторінки чи список) і збережіть його як стиль. Потім між стилями можна перемикатися одним дотиком."))
        st.styles.forEach { t ->
            val on = st.matches(t)
            Row(Modifier.fillMaxWidth().clickable {
                up { it.withStyle(t) }
                RozkladApp.store.cleanupPhotos()
            }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t.name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    Text(styleSummary(t), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (on) Icon(Icons.Filled.Check, tr("Зараз"), tint = MaterialTheme.colorScheme.primary)
                else IconButton({
                    // переписати стиль поточним виглядом
                    up { s -> s.copy(styles = s.styles.map { if (it.id == t.id) s.toStyle(t.id, t.name) else it }) }
                    Toast.makeText(context, tr("Стиль «%1» оновлено", t.name), Toast.LENGTH_SHORT).show()
                }) { Icon(Icons.Filled.Save, tr("Зберегти поточний вигляд у цей стиль")) }
                IconButton({ naming = t }) { Icon(Icons.Filled.Edit, tr("Перейменувати")) }
                IconButton({ deleting = t }) { Icon(Icons.Filled.Delete, tr("Видалити")) }
            }
        }
        OutlinedButton({ naming = SavedStyle("", "") }, Modifier.fillMaxWidth()) { Text(tr("Зберегти поточний вигляд як стиль")) }
    }
    naming?.let { t ->
        var name by remember(t) { mutableStateOf(t.name.ifEmpty { tr("Стиль %1", st.styles.size + 1) }) }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (t.id.isEmpty()) tr("Новий стиль") else tr("Перейменувати")) },
            text = { OutlinedTextField(name, { name = it.take(30) }, singleLine = true, label = { Text(tr("Назва")) }) },
            confirmButton = { TextButton({
                val n = name.trim().ifEmpty { tr("Стиль") }
                if (t.id.isEmpty()) up { s -> s.copy(styles = s.styles + s.toStyle("st_" + System.currentTimeMillis(), n)) }
                else up { s -> s.copy(styles = s.styles.map { if (it.id == t.id) it.copy(name = n) else it }) }
                naming = null
            }) { Text(tr("Зберегти")) } },
            dismissButton = { TextButton({ naming = null }) { Text(tr("Скасувати")) } },
        )
    }
    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            text = { Text(tr("Видалити стиль «%1»? Поточний вигляд не зміниться.", t.name)) },
            confirmButton = { TextButton({
                up { s -> s.copy(styles = s.styles.filter { it.id != t.id }) }
                RozkladApp.store.cleanupPhotos()
                deleting = null
            }) { Text(tr("Видалити"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ deleting = null }) { Text(tr("Скасувати")) } },
        )
    }
}
