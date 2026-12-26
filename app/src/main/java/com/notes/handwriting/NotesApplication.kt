package com.notes.handwriting

import android.app.Application
import com.notes.handwriting.billing.PlayBillingManager
import com.notes.handwriting.data.local.NotebookRepository
import com.notes.handwriting.data.local.NotesDatabase
import com.notes.handwriting.data.local.PreferencesRepository

class NotesApplication : Application() {
    val database: NotesDatabase by lazy { NotesDatabase.getInstance(this) }
    val notebookRepository: NotebookRepository by lazy { NotebookRepository(database.notebookDao()) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
    val playBillingManager: PlayBillingManager by lazy {
        PlayBillingManager(this) {
            preferencesRepository.setLifetimeUnlocked(true)
        }
    }
}
