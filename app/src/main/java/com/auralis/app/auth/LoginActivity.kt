package com.auralis.app.auth

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.auralis.app.MainActivity
import com.auralis.app.R
import com.auralis.app.api.FirebaseProvider
import com.auralis.app.databinding.ActivityLoginBinding
import kotlinx.coroutines.launch

/**
 * Login / Register screen with immersive gradient background.
 *
 * Flow:
 *   1. User enters email + password
 *   2. Supabase Auth sign-in or sign-up
 *   3. On success → session stored automatically → open MainActivity
 *   4. Toggle between Login and Create Account modes
 */
class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var googleSignInClient: GoogleSignInClient
    private var isRegisterMode = false

    private val googleSignInLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken != null) {
                firebaseAuthWithGoogle(idToken, account.displayName, account.email)
            } else {
                showError("Google sign-in failed: no ID token")
            }
        } catch (e: ApiException) {
            Log.w("LoginActivity", "Google sign-in failed", e)
            showError("Google sign-in failed: ${e.localizedMessage}")
        } finally {
            setLoading(false)
        }
    }

    private fun firebaseAuthWithGoogle(idToken: String, displayName: String?, email: String?) {
        setLoading(true)
        lifecycleScope.launch {
            try {
                FirebaseProvider.signInWithGoogle(idToken)
                val tm = TokenManager(this@LoginActivity)
                val userId = FirebaseProvider.getUserId(this@LoginActivity)
                tm.saveToken(FirebaseProvider.getAccessToken(this@LoginActivity) ?: "session")
                if (userId != null) tm.saveUserId(userId)
                if (!email.isNullOrBlank()) tm.saveEmail(email)
                if (!displayName.isNullOrBlank()) tm.saveUsername(displayName)
                navigateToMain()
            } catch (e: Exception) {
                showError("Google sign-in failed: ${e.localizedMessage}")
            } finally {
                setLoading(false)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Force dark theme
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
            androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
        )
        super.onCreate(savedInstanceState)

        // Already logged in — skip straight to main
        val tokenManager = TokenManager(this)
        if (FirebaseProvider.isLoggedIn(this) || tokenManager.isLoggedIn()) {
            tokenManager.touchSession()
            navigateToMain()
            return
        }

        // Configure Google Sign-In
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // Immersive dark status bar
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.loginButton.setOnClickListener { attemptAuth() }
        binding.toggleModeButton.setOnClickListener { toggleMode() }
        binding.forgotPasswordButton.setOnClickListener { attemptForgotPassword() }
        binding.googleSignInButton.setOnClickListener { attemptGoogleSignIn() }
    }

    private fun attemptGoogleSignIn() {
        setLoading(true)
        googleSignInClient.signOut().addOnCompleteListener {
            googleSignInLauncher.launch(googleSignInClient.signInIntent)
        }
    }

    private fun toggleMode() {
        isRegisterMode = !isRegisterMode
        if (isRegisterMode) {
            binding.loginTitle.text = "Create your account"
            binding.loginSubtitle.text = getString(R.string.login_register_subtitle)
            binding.loginButton.text = getString(R.string.login_register)
            binding.toggleModeButton.text = getString(R.string.login_switch_to_login)
            binding.nameLabel.visibility = View.VISIBLE
            binding.nameLayout.visibility = View.VISIBLE
            binding.forgotPasswordButton.visibility = View.GONE
        } else {
            binding.loginTitle.text = "Connect with Auralis"
            binding.loginSubtitle.text = getString(R.string.login_subtitle)
            binding.loginButton.text = getString(R.string.login)
            binding.toggleModeButton.text = getString(R.string.login_switch_to_register)
            binding.nameLabel.visibility = View.GONE
            binding.nameLayout.visibility = View.GONE
            binding.forgotPasswordButton.visibility = View.VISIBLE
        }
        binding.errorText.visibility = View.GONE
    }

    private fun attemptAuth() {
        val email = binding.emailInput.text?.toString().orEmpty().trim()
        val password = binding.passwordInput.text?.toString().orEmpty()
        val name = binding.nameInput.text?.toString().orEmpty().trim()

        // Basic client-side validation
        if (email.isBlank()) {
            binding.emailLayout.error = "Email is required"
            return
        }
        if (password.isBlank()) {
            binding.passwordLayout.error = "Password is required"
            return
        }
        if (isRegisterMode && password.length < 6) {
            binding.passwordLayout.error = "Password must be at least 6 characters"
            return
        }
        if (isRegisterMode && name.isBlank()) {
            binding.nameLayout.error = "Name is required"
            return
        }

        binding.emailLayout.error = null
        binding.passwordLayout.error = null
        binding.nameLayout.error = null
        setLoading(true)

        lifecycleScope.launch {
            try {
                if (isRegisterMode) {
                    FirebaseProvider.signUp(this@LoginActivity, email, password)
                } else {
                    FirebaseProvider.signIn(this@LoginActivity, email, password)
                }
                // Persist session in TokenManager for 50-day inactivity window
                val tm = TokenManager(this@LoginActivity)
                val userId = FirebaseProvider.getUserId(this@LoginActivity)
                tm.saveToken(FirebaseProvider.getAccessToken(this@LoginActivity) ?: "session")
                if (userId != null) tm.saveUserId(userId)
                tm.saveEmail(email)
                if (isRegisterMode && name.isNotBlank()) tm.saveUsername(name)
                navigateToMain()
            } catch (e: Exception) {
                val prefix = if (isRegisterMode) "Registration failed" else "Login failed"
                showError("$prefix: ${e.localizedMessage}")
            } finally {
                setLoading(false)
            }
        }
    }

    private fun attemptForgotPassword() {
        val email = binding.emailInput.text?.toString().orEmpty().trim()
        if (email.isBlank()) {
            binding.emailLayout.error = "Enter your email first"
            return
        }
        binding.emailLayout.error = null

        // Show confirmation dialog before sending reset email
        MaterialAlertDialogBuilder(this)
            .setTitle("Reset Password")
            .setMessage("We'll send a password reset link to:\n\n$email\n\nYou can set a new password from the link in your email.")
            .setPositiveButton("Send Reset Link") { _, _ ->
                setLoading(true)
                lifecycleScope.launch {
                    try {
                        FirebaseProvider.resetPassword(this@LoginActivity, email)
                        Toast.makeText(
                            this@LoginActivity,
                            "Reset email sent! Check your inbox.",
                            Toast.LENGTH_LONG
                        ).show()
                        showError("Check your email for the reset link.")
                        binding.errorText.setTextColor(android.graphics.Color.parseColor("#4DA3FF"))
                    } catch (e: Exception) {
                        showError("Failed: ${e.localizedMessage}")
                    } finally {
                        setLoading(false)
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun navigateToMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun setLoading(loading: Boolean) {
        binding.loginProgress.visibility = if (loading) View.VISIBLE else View.GONE
        binding.loginButton.isEnabled = !loading
        binding.toggleModeButton.isEnabled = !loading
        if (loading) binding.errorText.visibility = View.GONE
    }

    private fun showError(message: String) {
        binding.errorText.text = message
        binding.errorText.visibility = View.VISIBLE
    }
}
