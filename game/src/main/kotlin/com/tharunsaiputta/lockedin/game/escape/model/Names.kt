package com.tharunsaiputta.lockedin.game.escape.model

private val separators = Regex("[\\s_-]+")
private val ignoredCharacters = Regex("[^\\p{L}\\p{N} ]")
private val leadingArticle = Regex("^(the|a|an) ")

/** Reduces a name to the form used for comparing, so "The Desk-Drawer!" matches "desk drawer". */
fun normaliseName(text: String): String = text
    .lowercase()
    .replace(separators, " ")
    .replace(ignoredCharacters, "")
    .trim()
    .replace(leadingArticle, "")
