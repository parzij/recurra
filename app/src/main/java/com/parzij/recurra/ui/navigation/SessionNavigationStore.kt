package com.parzij.recurra.ui.navigation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import com.parzij.recurra.ui.auth.AuthSessionUi
import java.util.UUID

internal class SessionNavigationStore : ViewModel() {
    private var session: Pair<String, Long>? = null
    private var navigation: ProtectedNavigation? = null
    var hadAuthenticatedSession = false
        private set

    fun protectedNavigation(ready: AuthSessionUi.Ready): ProtectedNavigation {
        val key = ready.user.id to ready.sessionId
        if (session != key) {
            clearProtected()
            session = key
            navigation = ProtectedNavigation()
        }
        hadAuthenticatedSession = true
        return checkNotNull(navigation)
    }

    fun clearProtected(markAuthenticated: Boolean = false) {
        if (markAuthenticated) hadAuthenticatedSession = true
        navigation?.clear()
        navigation = null
        session = null
    }

    override fun onCleared() = clearProtected()
}

internal class ProtectedNavigation : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
    val key = UUID.randomUUID().toString()
    private var editorId: String? = null
    private var editor: ViewModelStoreOwner? = null

    fun editorFor(id: String): ViewModelStoreOwner {
        if (editorId != id) {
            clearEditor()
            editorId = id
            editor = object : ViewModelStoreOwner {
                override val viewModelStore = ViewModelStore()
            }
        }
        return checkNotNull(editor)
    }

    fun clearEditor() {
        editor?.viewModelStore?.clear()
        editor = null
        editorId = null
    }

    fun clear() {
        clearEditor()
        viewModelStore.clear()
    }
}
