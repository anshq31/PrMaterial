package com.ansh.prmaterial.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ansh.prmaterial.domain.model.UserProfile
import com.ansh.prmaterial.domain.repository.AuthRepository
import com.ansh.prmaterial.domain.usecase.SignInUseCase
import com.ansh.prmaterial.domain.usecase.SignOutUseCase
import com.ansh.prmaterial.domain.usecase.SignUpUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val user: UserProfile? = null,
    val error: String? = null
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val signInUseCase: SignInUseCase,
    private val signUpUseCase: SignUpUseCase,
    private val signOutUseCase: SignOutUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.currentUser.collect { user ->
                _state.update { it.copy(loading = false, user = user, error = null) }
            }
        }
    }

    fun signIn(email: String, password: String) = perform { signInUseCase(email, password); Unit }
    fun signInWithGoogleIdToken(idToken: String) = perform { authRepository.signInWithGoogleIdToken(idToken); Unit }
    fun showError(message: String) = _state.update { it.copy(error = message) }
    fun signUp(name: String, email: String, password: String) = perform { signUpUseCase(name, email, password); Unit }
    fun signOut() = perform { signOutUseCase() }
    fun clearError() = _state.update { it.copy(error = null) }

    private fun perform(action: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            try { action() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Throwable) {
                _state.update { it.copy(error = error.message ?: "Something went wrong. Please retry.") }
            } finally { _state.update { it.copy(busy = false) } }
        }
    }
}
