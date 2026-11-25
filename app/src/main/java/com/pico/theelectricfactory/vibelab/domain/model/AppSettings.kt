package com.pico.theelectricfactory.vibelab.domain.model

/** The languages the UI is translated into. English is the default. */
enum class Language(val tag: String) {
    EN("en"),
    ZH("zh"),
    ;

    companion object {
        /** First launch: Chinese when the device is set to any Chinese locale, English otherwise. */
        fun forDevice(languageTag: String?): Language =
            if (languageTag?.lowercase()?.let { it == "zh" || it.startsWith("zh-") || it.startsWith("zh_") } == true) ZH else EN

        fun fromTag(tag: String?): Language? = entries.firstOrNull { it.tag == tag }
    }
}

/** The player's choices from the Settings panel; saved on the device. */
data class AppSettings(
    val language: Language = Language.EN,
    val sounds: Boolean = true,
    val music: Boolean = true,
)
