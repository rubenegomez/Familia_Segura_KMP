package com.familiasegura.domain.model

private val JOIN_URL_REGEX = Regex("""/(?:join|unirse)/([A-Za-z0-9]{6})\b""")
private val CODE_LABEL_REGEX = Regex("""(?i)c[oó]digo[^A-Za-z0-9]{1,8}([A-Za-z0-9]{6})\b""")
private val TOKEN_ALNUM_REGEX = Regex("""\b([A-Z0-9]{6})\b""")

/**
 * Extrae el código de invitación de 6 caracteres aunque el usuario pegue
 * el mensaje completo de WhatsApp/Telegram/SMS o un enlace /familia/join/CODE.
 */
fun extractInviteCode(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.length <= 6) {
        return trimmed.uppercase().filter { it.isLetterOrDigit() }.take(6)
    }

    JOIN_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let {
        return it.uppercase()
    }
    CODE_LABEL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let {
        return it.uppercase()
    }

    val upperTokens = TOKEN_ALNUM_REGEX.findAll(trimmed.uppercase())
        .map { it.groupValues[1] }
        .toList()
    upperTokens.lastOrNull { token ->
        token.any { it.isDigit() } && token.any { it.isLetter() }
    }?.let { return it }

    upperTokens.lastOrNull()?.let { return it }

    return trimmed.uppercase().filter { it.isLetterOrDigit() }.take(6)
}
