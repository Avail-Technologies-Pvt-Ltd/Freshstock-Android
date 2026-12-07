package com.freshstock.pos.ui

import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Translates low-level SQLite, network, and HTTP exceptions into clear messages for POS staff
 * while keeping domain validation messages (e.g. insufficient stock, missing price) intact.
 */
fun friendlyErrorMessage(err: Throwable?, fallback: String): String {
    if (err == null) return fallback
    val raw = err.message?.trim().orEmpty()
    val lower = raw.lowercase()

    return when {
        err is UnknownHostException || err is ConnectException || err is NoRouteToHostException ->
            "Cannot reach the Online Portal right now. Please check your internet connection."
        err is SocketTimeoutException || lower.contains("timed out") ->
            "The connection timed out. Please try again in a moment."
        lower.contains("sqlite_constraint_unique") || lower.contains("unique constraint") -> {
            when {
                lower.contains("receipt_number") ->
                    "That receipt number was already recorded. Please tap Checkout again."
                lower.contains("username") ->
                    "That username is already in use. Please choose another username."
                else ->
                    "This record already exists. Please refresh and try again."
            }
        }
        lower.contains("sqlite_constraint_foreignkey") || lower.contains("foreign key constraint") ->
            "This item is linked to existing transactions and cannot be changed that way."
        lower.contains("sqlite_busy") || lower.contains("database is locked") ->
            "Storage is busy right now. Please wait a second and try again."
        lower.contains("sqlite") || lower.contains("sql_error") || lower.contains("syntax error") ->
            "Unable to save to local storage right now. Please try again."
        lower.contains("http 401") || lower.contains("http 403") ->
            "Portal authorization expired or access denied. Check your Portal pairing in Settings."
        lower.contains("http 404") ->
            "Online Portal service could not be found. Check the Portal URL in Settings."
        lower.contains("http 5") ->
            "The Online Portal is temporarily unavailable. Your local records are safe."
        lower.contains("failed to connect") || lower.contains("unable to resolve host") ->
            "No internet or Portal server connection available right now."
        raw.isBlank() ||
            lower.contains("nullpointer") ||
            lower.contains("numberformatexception") ||
            lower.contains("classcastexception") ->
            fallback
        else -> raw
    }
}
