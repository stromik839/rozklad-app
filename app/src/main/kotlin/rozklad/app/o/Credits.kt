package rozklad.app.o

import rozklad.app.o.core.tr

/**
 * Хто зробив «Розклад».
 *
 * Якщо ви змінили код і публікуєте свою версію:
 *  - [CREATOR], [CREATOR_DISPLAY] і знак автора (drawable/author_mark) лишаються як є — це умова
 *    ліцензії (див. NOTICE.md);
 *  - впишіть себе в [MODIFIED_BY] — «Про застосунок» покаже вас у розділі «Змінили код»;
 *  - вкажіть у [SOURCE_URL] свій репозиторій, щоб повідомлення про вашу версію приходили вам.
 */
object Credits {
    const val APP_NAME = "Розклад"

    /** Автор: ідея, рішення щодо вигляду й можливостей, напрям усього проєкту. */
    const val CREATOR = "Krysmed developer"
    const val CREATOR_DISPLAY = "𝗞𝗿𝘆𝘀𝗺𝗲𝗱 𝗱𝗲𝘃𝗲𝗹𝗼𝗽𝗲𝗿"
    const val CREATOR_LINK = "https://t.me/+Awp124F8mthjNDIy"

    /** Хто написав код. */
    val CODE_BY get() = tr("ШІ Claude (Anthropic)")

    const val SOURCE_URL = "https://github.com/stromik839/rozklad-app"

    val LICENSE_NAME get() = tr("GNU GPL 3.0 або новіша, з додатковими умовами про авторство")

    /** Людина (чи команда), що змінила код оригінального застосунку. */
    data class Modder(val name: String, val what: String = "", val link: String = "")

    /**
     * Ті, хто змінив код. В оригінальній версії — нікого.
     * Приклад: Modder("Ім’я", "додав …", "https://example.org")
     */
    val MODIFIED_BY: List<Modder> = emptyList()
}
