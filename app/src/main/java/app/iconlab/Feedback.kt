package app.iconlab

/** Opens a prefilled "new issue" page on this app's GitHub repo; the user reviews and submits in the browser. */
const val REPO_ISSUES = "https://github.com/MtndaleRedneck/IconLab/issues"
/** Private Google Form, like BingeMote's: the app opens it pre-filled; the user reviews and submits in the browser. */
const val BUG_FORM_URL = "https://docs.google.com/forms/d/e/1FAIpQLSeNBYwbuDMpOzpAWXSyF4NxIoZP3Dgg7kf-mlUak603wg3-Qg/viewform"
private const val MAX_TEXT = 3000
private const val MAX_ENCODED = 4500

/** The only things a feedback report carries besides what was typed. */
data class FeedbackContext(val appVersion: String, val androidVersion: String, val phoneModel: String, val display: String = "")

object Feedback {
    /** Trims the text so the encoded link stays well under the roughly 8 KB web servers accept. The preview shows this same trimmed text. */
    fun clean(text: String): String {
        var t = text.trim().take(MAX_TEXT)
        while (t.isNotEmpty() && enc(t).length > MAX_ENCODED) t = t.dropLast(50).trimEnd()
        return t
    }

    /** Exactly what is sent, shown before the button. */
    fun preview(text: String, c: FeedbackContext): String =
        "Message:\n${clean(text).ifEmpty { "(nothing written yet)" }}\n\nApp version: ${c.appVersion}\nAndroid version: ${c.androidVersion}\nPhone model: ${c.phoneModel}${displayLine(c)}"

    fun githubUrl(text: String, c: FeedbackContext): String {
        val t = clean(text)
        val title = "Feedback: " + t.lineSequence().firstOrNull().orEmpty().take(60)
        val body = "$t\n\n---\nApp version: ${c.appVersion}\nAndroid version: ${c.androidVersion}\nPhone model: ${c.phoneModel}${displayLine(c)}"
        return "$REPO_ISSUES/new?title=${enc(title)}&body=${enc(body)}"
    }

    fun formUrl(text: String, c: FeedbackContext): String =
        "$BUG_FORM_URL?usp=pp_url&entry.1980878269=${enc(clean(text) + (if (c.display.isBlank()) "" else "\n\nDisplay: ${c.display}"))}&entry.857472167=${enc(c.phoneModel)}" +
            "&entry.2017214675=${enc(c.androidVersion)}&entry.446486963=${enc(c.appVersion)}"

    private fun displayLine(c: FeedbackContext) = if (c.display.isBlank()) "" else "\nDisplay: ${c.display}"

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun context(version: String, ctx: android.content.Context? = null) = FeedbackContext(
        version,
        "${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})",
        listOf(android.os.Build.MANUFACTURER, android.os.Build.MODEL).filter { it.isNotBlank() }.joinToString(" "),
        displayInfo(ctx),
    )

    /** Font scale, density and window size: the bits that explain a layout bug. */
    private fun displayInfo(ctx: android.content.Context?): String = try {
        if (ctx == null) "" else {
            val cfg = ctx.resources.configuration
            val dm = ctx.resources.displayMetrics
            val dpiName = when {
                dm.densityDpi <= 240 -> "hdpi"
                dm.densityDpi <= 320 -> "xhdpi"
                dm.densityDpi <= 480 -> "xxhdpi"
                else -> "xxxhdpi"
            }
            "font scale %.2f, %d dpi (%s), screen %dx%d dp".format(cfg.fontScale, dm.densityDpi, dpiName, cfg.screenWidthDp, cfg.screenHeightDp)
        }
    } catch (e: Exception) { "" }
}
