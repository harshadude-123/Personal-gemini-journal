package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.JournalEntry
import com.example.model.JournalMessage
import com.example.model.UserProfile
import com.example.network.GeminiService
import com.example.repository.AuthRepository
import com.example.repository.JournalRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed interface AuthUiState {
    object Idle : AuthUiState
    object Loading : AuthUiState
    data class Error(val message: String) : AuthUiState
    data class Success(val user: UserProfile) : AuthUiState
}

class JournalViewModel(
    private val authRepository: AuthRepository = AuthRepository(),
    private val journalRepository: JournalRepository = JournalRepository(),
    private val geminiService: GeminiService = GeminiService()
) : ViewModel() {

    val currentUser: StateFlow<UserProfile?> = authRepository.currentUserFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.currentUserProfile)

    private val _authUiState = MutableStateFlow<AuthUiState>(AuthUiState.Idle)
    val authUiState: StateFlow<AuthUiState> = _authUiState.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedMoodFilter = MutableStateFlow<String?>(null)
    val selectedMoodFilter: StateFlow<String?> = _selectedMoodFilter.asStateFlow()

    // Real-time raw entries from Firestore based on logged-in user
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val rawJournalEntries: StateFlow<List<JournalEntry>> = currentUser.flatMapLatest { user ->
        if (user != null) {
            journalRepository.getJournalEntriesFlow(user.uid)
        } else {
            flowOf(emptyList())
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Filtered entries for display
    val filteredJournalEntries: StateFlow<List<JournalEntry>> = combine(
        rawJournalEntries,
        searchQuery,
        selectedMoodFilter
    ) { entries, query, mood ->
        entries.filter { entry ->
            val matchesQuery = query.isBlank() ||
                    entry.title.contains(query, ignoreCase = true) ||
                    entry.content.contains(query, ignoreCase = true) ||
                    entry.summary.contains(query, ignoreCase = true) ||
                    entry.tags.any { it.contains(query, ignoreCase = true) }

            val matchesMood = mood == null || entry.mood.equals(mood, ignoreCase = true)

            matchesQuery && matchesMood
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeEntry = MutableStateFlow<JournalEntry?>(null)
    val activeEntry: StateFlow<JournalEntry?> = _activeEntry.asStateFlow()

    private val _dailyPrompts = MutableStateFlow<List<String>>(
        listOf(
            "What brought an unexpected smile or sense of peace today?",
            "What is one emotion you navigated, and what was it trying to teach you?",
            "Describe a boundary or choice you made that honored your well-being.",
            "If you could whisper one encouraging sentence to yourself right now, what would it be?"
        )
    )
    val dailyPrompts: StateFlow<List<String>> = _dailyPrompts.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _isSynthesizing = MutableStateFlow(false)
    val isSynthesizing: StateFlow<Boolean> = _isSynthesizing.asStateFlow()

    private val _growthSynthesisText = MutableStateFlow<String?>(null)
    val growthSynthesisText: StateFlow<String?> = _growthSynthesisText.asStateFlow()

    private val _snackMessage = MutableStateFlow<String?>(null)
    val snackMessage: StateFlow<String?> = _snackMessage.asStateFlow()

    init {
        fetchDailyPrompts()
    }

    // --- Authentication Actions ---

    fun signInWithGoogle(context: Context) {
        viewModelScope.launch {
            _authUiState.value = AuthUiState.Loading
            val result = authRepository.signInWithGoogle(context)
            result.onSuccess { user ->
                _authUiState.value = AuthUiState.Success(user)
                _snackMessage.value = "Welcome back, ${user.displayName}!"
            }.onFailure { err ->
                _authUiState.value = AuthUiState.Error(err.message ?: "Google Sign-In failed")
            }
        }
    }

    fun signInWithEmail(email: String, pass: String) {
        if (email.isBlank() || pass.isBlank()) {
            _authUiState.value = AuthUiState.Error("Please enter email and password")
            return
        }
        viewModelScope.launch {
            _authUiState.value = AuthUiState.Loading
            val result = authRepository.signInWithEmail(email.trim(), pass.trim())
            result.onSuccess { user ->
                _authUiState.value = AuthUiState.Success(user)
                _snackMessage.value = "Signed in as ${user.displayName}"
            }.onFailure { err ->
                _authUiState.value = AuthUiState.Error(err.message ?: "Invalid email or password")
            }
        }
    }

    fun signUpWithEmail(email: String, pass: String, displayName: String) {
        if (email.isBlank() || pass.isBlank()) {
            _authUiState.value = AuthUiState.Error("Please enter email and password")
            return
        }
        viewModelScope.launch {
            _authUiState.value = AuthUiState.Loading
            val name = displayName.ifBlank { "Journaler" }
            val result = authRepository.signUpWithEmail(email.trim(), pass.trim(), name.trim())
            result.onSuccess { user ->
                _authUiState.value = AuthUiState.Success(user)
                _snackMessage.value = "Welcome to Gemini Journal, $name!"
            }.onFailure { err ->
                _authUiState.value = AuthUiState.Error(err.message ?: "Registration failed")
            }
        }
    }

    fun signInWithDemo(demoName: String = "Private Explorer") {
        viewModelScope.launch {
            _authUiState.value = AuthUiState.Loading
            val result = authRepository.signInWithDemoAccount(demoName)
            result.onSuccess { user ->
                _authUiState.value = AuthUiState.Success(user)
                _snackMessage.value = "Quick session started for ${user.displayName}"
            }.onFailure { err ->
                _authUiState.value = AuthUiState.Error(err.message ?: "Demo sign in failed")
            }
        }
    }

    fun signOut() {
        authRepository.signOut()
        _activeEntry.value = null
        _growthSynthesisText.value = null
        _authUiState.value = AuthUiState.Idle
        _snackMessage.value = "Signed out successfully"
    }

    fun clearAuthError() {
        _authUiState.value = AuthUiState.Idle
    }

    fun clearSnackMessage() {
        _snackMessage.value = null
    }

    // --- Search & Mood Filters ---

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setMoodFilter(mood: String?) {
        _selectedMoodFilter.value = if (_selectedMoodFilter.value == mood) null else mood
    }

    // --- Journal Entry Management ---

    fun createNewEntry(initialPrompt: String? = null) {
        val user = currentUser.value ?: return
        val dateFormatted = SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(Date())
        val defaultContent = if (!initialPrompt.isNullOrBlank()) {
            "Prompt: $initialPrompt\n\n"
        } else {
            ""
        }
        val newEntry = JournalEntry(
            id = UUID.randomUUID().toString(),
            userId = user.uid,
            title = "Reflection - $dateFormatted",
            content = defaultContent,
            mood = "Reflective",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        _activeEntry.value = newEntry
    }

    fun selectEntry(entry: JournalEntry) {
        _activeEntry.value = entry
    }

    fun closeActiveEntry() {
        _activeEntry.value = null
    }

    fun updateActiveEntryDraft(
        title: String,
        content: String,
        mood: String,
        tags: List<String>
    ) {
        _activeEntry.value = _activeEntry.value?.copy(
            title = title,
            content = content,
            mood = mood,
            tags = tags,
            updatedAt = System.currentTimeMillis()
        )
    }

    fun saveCurrentEntry(
        title: String,
        content: String,
        mood: String,
        tags: List<String>
    ) {
        val user = currentUser.value ?: return
        val current = _activeEntry.value ?: return

        val updated = current.copy(
            userId = user.uid,
            title = title.ifBlank { "Untitled Reflection" },
            content = content,
            mood = mood,
            tags = tags,
            updatedAt = System.currentTimeMillis()
        )

        _activeEntry.value = updated

        viewModelScope.launch {
            val res = journalRepository.saveJournalEntry(updated)
            res.onSuccess { saved ->
                _activeEntry.value = saved
                _snackMessage.value = "Saved securely to Firestore"
            }.onFailure { err ->
                _snackMessage.value = "Saved locally: ${err.message}"
            }
        }
    }

    fun deleteEntry(entryId: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            journalRepository.deleteJournalEntry(user.uid, entryId)
            if (_activeEntry.value?.id == entryId) {
                _activeEntry.value = null
            }
            _snackMessage.value = "Journal entry removed"
        }
    }

    // --- Gemini AI Features ---

    fun analyzeAndSummarizeCurrentEntry() {
        val entry = _activeEntry.value ?: return
        if (entry.content.isBlank()) {
            _snackMessage.value = "Write a few thoughts first before analyzing"
            return
        }

        viewModelScope.launch {
            _isAnalyzing.value = true
            val result = geminiService.analyzeAndSummarizeJournal(
                title = entry.title,
                content = entry.content,
                mood = entry.mood
            )
            _isAnalyzing.value = false

            result.onSuccess { analysis ->
                val updated = entry.copy(
                    summary = analysis.summary,
                    keyInsights = analysis.keyInsights,
                    tags = (entry.tags + analysis.detectedThemes).distinct(),
                    updatedAt = System.currentTimeMillis()
                )
                _activeEntry.value = updated
                journalRepository.saveJournalEntry(updated)
                _snackMessage.value = "Gemini reflection summary generated!"
            }.onFailure { err ->
                _snackMessage.value = "AI analysis note: ${err.message}"
            }
        }
    }

    fun sendJournalChatMessage(userPrompt: String) {
        val entry = _activeEntry.value ?: return
        if (userPrompt.isBlank()) return

        val userMessage = JournalMessage(
            id = UUID.randomUUID().toString(),
            sender = "user",
            text = userPrompt.trim(),
            timestamp = System.currentTimeMillis()
        )

        val updatedConvs = entry.conversations + userMessage
        val intermediateEntry = entry.copy(
            conversations = updatedConvs,
            updatedAt = System.currentTimeMillis()
        )
        _activeEntry.value = intermediateEntry

        viewModelScope.launch {
            _isChatStreaming.value = true
            val result = geminiService.generateJournalChatResponse(
                journalTitle = entry.title,
                journalContent = entry.content,
                conversationHistory = intermediateEntry.conversations,
                newPrompt = userPrompt
            )
            _isChatStreaming.value = false

            result.onSuccess { replyText ->
                val geminiMessage = JournalMessage(
                    id = UUID.randomUUID().toString(),
                    sender = "gemini",
                    text = replyText,
                    timestamp = System.currentTimeMillis()
                )
                val finalConvs = updatedConvs + geminiMessage
                val finalEntry = intermediateEntry.copy(
                    conversations = finalConvs,
                    updatedAt = System.currentTimeMillis()
                )
                _activeEntry.value = finalEntry
                journalRepository.saveJournalEntry(finalEntry)
            }.onFailure { err ->
                val errorMessage = JournalMessage(
                    id = UUID.randomUUID().toString(),
                    sender = "gemini",
                    text = "I encountered an issue reflecting on this: ${err.message}. Your thoughts are still safely recorded.",
                    timestamp = System.currentTimeMillis()
                )
                val finalConvs = updatedConvs + errorMessage
                val finalEntry = intermediateEntry.copy(conversations = finalConvs)
                _activeEntry.value = finalEntry
            }
        }
    }

    fun fetchDailyPrompts() {
        viewModelScope.launch {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val timeOfDay = when (hour) {
                in 5..11 -> "morning"
                in 12..17 -> "afternoon"
                in 18..21 -> "evening"
                else -> "quiet night"
            }
            val recentThemes = rawJournalEntries.value.take(3).flatMap { it.tags }.distinct()
            val result = geminiService.generateDailyReflectionPrompts(timeOfDay, recentThemes)
            result.onSuccess { prompts ->
                if (prompts.isNotEmpty()) {
                    _dailyPrompts.value = prompts
                }
            }
        }
    }

    fun synthesizeRecentJournals() {
        val entries = rawJournalEntries.value
        if (entries.isEmpty()) {
            _snackMessage.value = "Create a few journal entries first to generate a growth synthesis"
            return
        }

        viewModelScope.launch {
            _isSynthesizing.value = true
            val formattedOverview = entries.take(5).joinToString("\n\n") { entry ->
                "Entry Date: ${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(entry.createdAt))}\n" +
                        "Mood: ${entry.mood}\n" +
                        "Title: ${entry.title}\n" +
                        "Summary/Content: ${entry.summary.ifBlank { entry.content.take(150) }}"
            }

            val result = geminiService.synthesizeEntries(formattedOverview)
            _isSynthesizing.value = false

            result.onSuccess { synthesis ->
                _growthSynthesisText.value = synthesis
            }.onFailure { err ->
                _snackMessage.value = "Synthesis note: ${err.message}"
            }
        }
    }

    fun dismissGrowthSynthesis() {
        _growthSynthesisText.value = null
    }
}
