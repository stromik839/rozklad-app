package rozklad.app.o.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf

/** Екрани застосунку. Головний — завжди внизу стосу. */
sealed class Screen {
    data object Home : Screen()
    data object Settings : Screen()
    data object ScheduleInfo : Screen()
    data object Appearance : Screen()
    data object Wallpaper : Screen()
    data object Blocks : Screen()
    data class BlockEdit(val id: String) : Screen()
    data object WidgetSettings : Screen()
    data object About : Screen()
    data object Protection : Screen()
    data object Help : Screen()
    data object Receive : Screen()
    data object Share : Screen()
    /** Редактор розкладу; [newTable] — одразу додати нову свою таблицю й відкрити її вкладку. */
    data class Editor(val newTable: Boolean = false) : Screen()
}

class Navigator {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    val canBack: Boolean get() = stack.size > 1
    fun push(s: Screen) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
    /** Замінити поточний екран (наприклад, «Отримати» → «Головний» після прийняття). */
    fun replace(s: Screen) { if (stack.size > 1) stack[stack.lastIndex] = s else stack.add(s) }
}

val LocalNav = staticCompositionLocalOf { Navigator() }
