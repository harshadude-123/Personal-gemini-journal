package com.example.repository

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.example.model.UserProfile
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {

    val currentUserFlow: Flow<UserProfile?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            trySend(user?.toUserProfile())
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.toUserProfile())
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    val currentUserId: String?
        get() = auth.currentUser?.uid

    val currentUserProfile: UserProfile?
        get() = auth.currentUser?.toUserProfile()

    /**
     * Signs in using Google via Credential Manager
     */
    suspend fun signInWithGoogle(context: Context, serverClientId: String? = null): Result<UserProfile> {
        return try {
            val credentialManager = CredentialManager.create(context)
            
            val googleIdOptionBuilder = GetGoogleIdOption.Builder()
                .setAutoSelectEnabled(false)

            if (!serverClientId.isNullOrBlank()) {
                googleIdOptionBuilder.setServerClientId(serverClientId)
            } else {
                // If no web client ID is explicitly provided, we try with standard option
                googleIdOptionBuilder.setFilterByAuthorizedAccounts(false)
            }

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOptionBuilder.build())
                .build()

            val result = credentialManager.getCredential(context = context, request = request)
            val credential = result.credential

            if (credential is androidx.credentials.CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken
                val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = auth.signInWithCredential(authCredential).await()
                val firebaseUser = authResult.user
                    ?: return Result.failure(IllegalStateException("Failed to retrieve user after Google Auth"))
                Result.success(firebaseUser.toUserProfile())
            } else {
                Result.failure(IllegalStateException("Unexpected credential type: ${credential.javaClass.name}"))
            }
        } catch (e: GetCredentialException) {
            Log.e("AuthRepository", "Credential Manager error", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e("AuthRepository", "Google Sign In error", e)
            Result.failure(e)
        }
    }

    /**
     * Sign in with email and password
     */
    suspend fun signInWithEmail(email: String, pass: String): Result<UserProfile> {
        return try {
            val result = auth.signInWithEmailAndPassword(email, pass).await()
            val user = result.user ?: return Result.failure(IllegalStateException("User not found"))
            Result.success(user.toUserProfile())
        } catch (e: Exception) {
            Log.e("AuthRepository", "Email Sign In error", e)
            Result.failure(e)
        }
    }

    /**
     * Register with email and password
     */
    suspend fun signUpWithEmail(email: String, pass: String, displayName: String): Result<UserProfile> {
        return try {
            val result = auth.createUserWithEmailAndPassword(email, pass).await()
            val user = result.user ?: return Result.failure(IllegalStateException("User creation failed"))
            val profileUpdates = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(displayName)
                .build()
            user.updateProfile(profileUpdates).await()
            Result.success(user.toUserProfile().copy(displayName = displayName))
        } catch (e: Exception) {
            Log.e("AuthRepository", "Email Sign Up error", e)
            Result.failure(e)
        }
    }

    /**
     * Sign in anonymously / quick demo access for instant testing
     */
    suspend fun signInWithDemoAccount(demoName: String = "Explorer"): Result<UserProfile> {
        return try {
            // Use custom anonymous sign-in or custom email demo session
            val randomTag = UUID.randomUUID().toString().take(6)
            val demoEmail = "demo_${randomTag}@geminijournal.app"
            val demoPass = "DemoPass123!"
            val result = auth.createUserWithEmailAndPassword(demoEmail, demoPass).await()
            val user = result.user ?: return Result.failure(IllegalStateException("Demo session creation failed"))
            val profileUpdates = com.google.firebase.auth.UserProfileChangeRequest.Builder()
                .setDisplayName(demoName)
                .build()
            user.updateProfile(profileUpdates).await()
            Result.success(user.toUserProfile().copy(displayName = demoName))
        } catch (e: Exception) {
            Log.e("AuthRepository", "Demo sign in error", e)
            Result.failure(e)
        }
    }

    fun signOut() {
        auth.signOut()
    }

    private fun FirebaseUser.toUserProfile(): UserProfile {
        return UserProfile(
            uid = uid,
            email = email ?: "user@journal.private",
            displayName = displayName?.ifBlank { null } ?: email?.substringBefore("@")?.replaceFirstChar { it.uppercase() } ?: "Journaler",
            photoUrl = photoUrl?.toString(),
            isAnonymous = isAnonymous
        )
    }
}
