package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DatingFetchResult
import com.example.data.DatingSupabaseService
import com.example.data.DatingSwipeResult
import com.example.ui.screens.updates.dating.DatingCatalog
import com.example.ui.screens.updates.dating.DatingFilter
import com.example.ui.screens.updates.dating.DatingMatch
import com.example.ui.screens.updates.dating.DatingProfile
import com.example.ui.screens.updates.dating.DatingUiState
import com.example.ui.screens.updates.dating.ReportReason
import com.example.ui.screens.updates.dating.SwipeAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

class DatingViewModel(
    application: Application,
    private val service: DatingSupabaseService = DatingSupabaseService()
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, DatingSupabaseService())

    private val _uiState = MutableStateFlow(DatingUiState())
    val uiState: StateFlow<DatingUiState> = _uiState.asStateFlow()

    private var cachedAllActiveProfiles: List<DatingProfile> = emptyList()
    private var lastLoadedUserId: String = ""

    fun ensureLoaded(userId: String) {
        if (userId.isBlank()) return
        if (lastLoadedUserId == userId && _uiState.value.lastSyncedAtMs > 0L) return
        refresh(userId)
    }

    fun refresh(userId: String) {
        if (userId.isBlank()) return
        lastLoadedUserId = userId
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        viewModelScope.launch {
            when (val res = service.fetchWorkspace(userId)) {
                is DatingFetchResult.Success -> {
                    val snap = res.snapshot
                    cachedAllActiveProfiles = snap.allActiveProfiles
                    _uiState.update { curr ->
                        val nextDeck = DatingCatalog.filterDiscoverDeck(
                            allProfiles = cachedAllActiveProfiles,
                            myUserId = userId,
                            swipedOutIds = snap.swipedOutIds,
                            blockedUserIds = snap.blockedUserIds,
                            filter = curr.filter
                        )
                        curr.copy(
                            isLoading = false,
                            schemaMissing = false,
                            errorMessage = null,
                            myProfile = snap.myProfile,
                            discoverCandidates = nextDeck,
                            incomingLikes = snap.incomingLikes,
                            matches = snap.matches,
                            swipedOutIds = snap.swipedOutIds,
                            blockedUserIds = snap.blockedUserIds,
                            lastSyncedAtMs = System.currentTimeMillis()
                        )
                    }
                }
                DatingFetchResult.SchemaMissing -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            schemaMissing = true,
                            errorMessage = "Date Me tables are not yet deployed on Supabase. Run supabase/dating_schema.sql in your SQL Editor."
                        )
                    }
                }
                is DatingFetchResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun updateFilter(userId: String, filter: DatingFilter) {
        _uiState.update { curr ->
            val nextDeck = DatingCatalog.filterDiscoverDeck(
                allProfiles = cachedAllActiveProfiles,
                myUserId = userId,
                swipedOutIds = curr.swipedOutIds,
                blockedUserIds = curr.blockedUserIds,
                filter = filter
            )
            curr.copy(filter = filter, discoverCandidates = nextDeck)
        }
    }

    fun resetFilters(userId: String) {
        updateFilter(userId, DatingFilter())
    }

    fun swipe(userId: String, target: DatingProfile, action: SwipeAction) {
        if (userId.isBlank() || target.userId.isBlank()) return
        // Optimistically advance the card deck immediately for snappy Tinder physics
        _uiState.update { curr ->
            val updatedSwiped = curr.swipedOutIds + target.userId
            val nextDeck = curr.discoverCandidates.filterNot { it.userId == target.userId }
            val nextIncoming = curr.incomingLikes.filterNot { it.profile.userId == target.userId }
            curr.copy(
                swipedOutIds = updatedSwiped,
                discoverCandidates = nextDeck,
                incomingLikes = nextIncoming,
                lastPassedProfile = if (action == SwipeAction.PASS) target else curr.lastPassedProfile
            )
        }

        viewModelScope.launch {
            when (val res = service.recordSwipe(userId, target.userId, action, target)) {
                is DatingSwipeResult.Recorded -> {
                    val newMatch = res.matched
                    if (newMatch != null) {
                        _uiState.update { curr ->
                            val updatedMatches = (listOf(newMatch) + curr.matches).distinctBy { it.matchId }
                            curr.copy(
                                matches = updatedMatches,
                                freshMatch = newMatch,
                                lastPassedProfile = if (curr.lastPassedProfile?.userId == target.userId) null else curr.lastPassedProfile
                            )
                        }
                    } else if (action == SwipeAction.SUPER_LIKE) {
                        _uiState.update { it.copy(infoMessage = "Super Like sent to ${target.displayName}!") }
                    }
                }
                DatingSwipeResult.SchemaMissing -> {
                    _uiState.update { it.copy(schemaMissing = true, errorMessage = "Deploy supabase/dating_schema.sql to save likes and matches.") }
                }
                is DatingSwipeResult.Error -> {
                    // Revert optimistic removal on network error
                    _uiState.update { curr ->
                        val revertedSwiped = curr.swipedOutIds - target.userId
                        val rebuilt = DatingCatalog.filterDiscoverDeck(
                            allProfiles = cachedAllActiveProfiles,
                            myUserId = userId,
                            swipedOutIds = revertedSwiped,
                            blockedUserIds = curr.blockedUserIds,
                            filter = curr.filter
                        )
                        curr.copy(
                            swipedOutIds = revertedSwiped,
                            discoverCandidates = rebuilt,
                            errorMessage = res.message
                        )
                    }
                }
            }
        }
    }

    fun undoLastPass(userId: String) {
        val target = _uiState.value.lastPassedProfile ?: return
        _uiState.update { curr ->
            val reverted = curr.swipedOutIds - target.userId
            val nextDeck = listOf(target) + curr.discoverCandidates.filterNot { it.userId == target.userId }
            curr.copy(
                swipedOutIds = reverted,
                discoverCandidates = nextDeck,
                lastPassedProfile = null,
                infoMessage = "Brought back ${target.displayName}"
            )
        }
        viewModelScope.launch {
            service.undoPassSwipe(userId, target.userId)
        }
    }

    fun dismissFreshMatch() {
        _uiState.update { it.copy(freshMatch = null) }
    }

    fun saveProfile(profile: DatingProfile, onSaved: () -> Unit = {}) {
        _uiState.update { it.copy(isSavingProfile = true, errorMessage = null) }
        viewModelScope.launch {
            service.upsertProfile(profile).fold(
                onSuccess = { saved ->
                    cachedAllActiveProfiles = (listOf(saved) + cachedAllActiveProfiles).distinctBy { it.userId }
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            myProfile = saved,
                            infoMessage = if (saved.isActive) "Date Me profile saved!" else "Date Me profile paused."
                        )
                    }
                    onSaved()
                    refresh(saved.userId)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            errorMessage = err.message ?: "Failed to save Date Me profile."
                        )
                    }
                }
            )
        }
    }

    fun toggleProfileActive(userId: String, active: Boolean) {
        val current = _uiState.value.myProfile ?: return
        saveProfile(current.copy(userId = userId, isActive = active))
    }

    fun uploadPhotoFromUri(
        userId: String,
        uri: Uri,
        onUploaded: (String) -> Unit
    ) {
        _uiState.update { it.copy(isUploadingPhoto = true, errorMessage = null) }
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                compressImageUri(uri)
            }
            if (bytes == null) {
                _uiState.update { it.copy(isUploadingPhoto = false, errorMessage = "Could not read selected image.") }
                return@launch
            }
            val url = service.uploadDatingPhoto(userId, bytes, "image/jpeg")
            _uiState.update { it.copy(isUploadingPhoto = false) }
            if (!url.isNullOrBlank()) {
                onUploaded(url)
            } else {
                _uiState.update { it.copy(errorMessage = "Photo upload failed. Check your connection and storage bucket.") }
            }
        }
    }

    fun unmatch(match: DatingMatch) {
        _uiState.update { curr ->
            curr.copy(
                matches = curr.matches.filterNot { it.matchId == match.matchId },
                infoMessage = "Unmatched ${match.profile?.displayName ?: "user"}"
            )
        }
        viewModelScope.launch {
            service.unmatch(match.matchId)
        }
    }

    fun blockOrReportUser(
        reporterId: String,
        targetId: String,
        targetName: String,
        block: Boolean,
        reason: ReportReason,
        details: String
    ) {
        val actionType = if (block) "BLOCK" else "REPORT"
        if (block) {
            _uiState.update { curr ->
                val updatedBlocked = curr.blockedUserIds + targetId
                curr.copy(
                    blockedUserIds = updatedBlocked,
                    discoverCandidates = curr.discoverCandidates.filterNot { it.userId == targetId },
                    incomingLikes = curr.incomingLikes.filterNot { it.profile.userId == targetId },
                    matches = curr.matches.filterNot { it.otherUserId == targetId },
                    infoMessage = "Blocked $targetName"
                )
            }
        } else {
            _uiState.update { it.copy(infoMessage = "Report submitted for $targetName. Thank you for keeping Yaga safe.") }
        }
        viewModelScope.launch {
            service.submitBlockOrReport(reporterId, targetId, actionType, reason, details)
        }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    private fun compressImageUri(uri: Uri): ByteArray? {
        return try {
            val resolver = getApplication<Application>().contentResolver
            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            var sample = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / sample > 1080) {
                sample *= 2
            }
            val decoded = BitmapFactory.decodeByteArray(
                rawBytes,
                0,
                rawBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            ) ?: return null

            val out = ByteArrayOutputStream()
            decoded.compress(Bitmap.CompressFormat.JPEG, 82, out)
            decoded.recycle()
            out.toByteArray()
        } catch (_: Throwable) {
            null
        }
    }
}
