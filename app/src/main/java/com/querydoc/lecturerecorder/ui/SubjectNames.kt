package com.querydoc.lecturerecorder.ui

import java.util.Locale

/** Loose subject-name matching shared by the group-library UI. */
fun subjectNamesMatch(left: String?, right: String?): Boolean {
    fun normalize(value: String?): String = value.orEmpty()
        .lowercase(Locale("ru"))
        .replace('ё', 'е')
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

    val a = normalize(left)
    val b = normalize(right)
    if (a.isBlank() || b.isBlank()) return false
    if (a == b || a.contains(b) || b.contains(a)) return true
    val tokensA = a.split(' ').filter { it.length >= 3 }
    val tokensB = b.split(' ').filter { it.length >= 3 }
    for (token in tokensA) {
        for (other in tokensB) {
            if (token == other) return true
            if (token.length >= 5 && other.length >= 5 && token.take(5) == other.take(5)) return true
        }
    }
    return false
}
