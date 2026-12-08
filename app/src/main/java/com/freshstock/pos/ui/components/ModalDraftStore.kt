package com.freshstock.pos.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.snapshots.SnapshotStateMap

/**
 * Session-scoped in-memory draft store for input modals.
 * Preserves typed values whenever a modal is dismissed/closed without submitting,
 * and clears a modal's keys only when the user commits/saves or logs out.
 */
class ModalDraftStore {
    private val values = mutableMapOf<String, Any?>()

    @Suppress("UNCHECKED_CAST")
    fun <T> getOrPut(key: String, defaultValue: () -> T): T {
        return if (values.containsKey(key)) {
            values[key] as T
        } else {
            defaultValue().also { values[key] = it }
        }
    }

    fun <T> set(key: String, value: T) {
        values[key] = value
    }

    fun hasKey(key: String): Boolean = values.containsKey(key)

    fun clearPrefix(prefix: String) {
        val iter = values.keys.iterator()
        while (iter.hasNext()) {
            if (iter.next().startsWith(prefix)) {
                iter.remove()
            }
        }
    }

    fun clearAll() {
        values.clear()
    }
}

val LocalModalDrafts = compositionLocalOf { ModalDraftStore() }

@Composable
fun <T> rememberModalDraft(
    draftKey: String,
    initialValue: () -> T
): MutableState<T> {
    val store = LocalModalDrafts.current
    val backingState = remember(draftKey, store) {
        mutableStateOf(store.getOrPut(draftKey, initialValue))
    }
    return remember(draftKey, store, backingState) {
        object : MutableState<T> by backingState {
            override var value: T
                get() = backingState.value
                set(newValue) {
                    backingState.value = newValue
                    store.set(draftKey, newValue)
                }
        }
    }
}

@Composable
fun <T> rememberModalDraftList(
    draftKey: String,
    initialValue: () -> List<T> = { emptyList() }
): SnapshotStateList<T> {
    val store = LocalModalDrafts.current
    return remember(draftKey, store) {
        store.getOrPut(draftKey) {
            mutableStateListOf<T>().apply { addAll(initialValue()) }
        }
    }
}

@Composable
fun <K, V> rememberModalDraftMap(
    draftKey: String,
    initialValue: () -> Map<K, V> = { emptyMap() }
): SnapshotStateMap<K, V> {
    val store = LocalModalDrafts.current
    return remember(draftKey, store) {
        store.getOrPut(draftKey) {
            mutableStateMapOf<K, V>().apply { putAll(initialValue()) }
        }
    }
}
