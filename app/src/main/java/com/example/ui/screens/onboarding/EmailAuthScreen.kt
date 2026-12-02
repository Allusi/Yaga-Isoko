package com.example.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

private val EMAIL_PATTERN = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

@Composable
fun EmailAuthScreen(
    onEmailAuthSubmit: (email: String, password: String, isSignUp: Boolean, onResult: (String) -> Unit) -> Unit,
    onSendPasswordReset: (email: String, onResult: (Boolean, String) -> Unit) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var showNotFoundSuggestion by remember { mutableStateOf(false) }
    var showAlreadyExistsSuggestion by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var resetEmailInput by remember { mutableStateOf("") }
    var resetStatusMessage by remember { mutableStateOf<String?>(null) }
    var isSendingReset by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val isEmailValid = remember(email) { EMAIL_PATTERN.matches(email.trim()) }

    fun clearNotices() {
        errorMessage = null
        infoMessage = null
        showNotFoundSuggestion = false
        showAlreadyExistsSuggestion = false
    }

    fun submitAuth() {
        if (isLoading) return
        val trimmedEmail = email.trim()
        val trimmedPassword = password.trim()
        if (!EMAIL_PATTERN.matches(trimmedEmail)) {
            errorMessage = "Please enter a valid email address."
            return
        }
        if (trimmedPassword.length < 6) {
            errorMessage = "Password must be at least 6 characters."
            return
        }

        isLoading = true
        clearNotices()
        focusManager.clearFocus()

        onEmailAuthSubmit(trimmedEmail, trimmedPassword, isSignUp) { result ->
            isLoading = false
            when {
                result == "USER_NOT_FOUND" -> {
                    showNotFoundSuggestion = true
                }
                result == "USER_ALREADY_EXISTS" -> {
                    showAlreadyExistsSuggestion = true
                }
                result == "INVALID_CREDENTIALS" -> {
                    errorMessage = "Incorrect email or password. Please check your credentials and try again."
                }
                result == "EMAIL_NOT_CONFIRMED" -> {
                    errorMessage = "Please confirm your email address from your inbox before signing in."
                }
                result == "EMAIL_CONFIRMATION_REQUIRED" -> {
                    infoMessage = "Account created! Please check your email inbox to confirm your address, then sign in."
                    isSignUp = false
                }
                result.startsWith("ERROR:") -> {
                    errorMessage = result.removePrefix("ERROR:").ifBlank {
                        "Authentication failed. Please try again."
                    }
                }
                result == "LOGGED_IN" || result == "PROCEED_TO_SETUP" -> {
                    // Handled by ViewModel navigation
                }
                else -> {
                    errorMessage = "Unable to complete request. Please try again."
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OnboardingTopHeroHeader(
                stepIndex = 1,
                totalSteps = 3,
                stepLabel = if (isSignUp) "New Merchant & Member" else "Account Access",
                title = if (isSignUp) "Create Your Account" else "Welcome Back",
                subtitle = if (isSignUp) {
                    "Join friends and local merchants across Burundi in under a minute."
                } else {
                    "Sign in with your email to sync chats, orders, and your Isoko storefront."
                },
                onBack = { if (!isLoading) onBack() }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 540.dp)
                    .padding(horizontal = 20.dp)
                    .offset(y = (-16).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Segmented Auth Mode Switcher
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AuthModeSegmentTab(
                                label = "Sign In",
                                icon = Icons.AutoMirrored.Filled.Login,
                                selected = !isSignUp,
                                enabled = !isLoading,
                                onClick = {
                                    isSignUp = false
                                    clearNotices()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_mode_signin_tab")
                            )
                            AuthModeSegmentTab(
                                label = "Create Account",
                                icon = Icons.Default.PersonAdd,
                                selected = isSignUp,
                                enabled = !isLoading,
                                onClick = {
                                    isSignUp = true
                                    clearNotices()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("auth_mode_signup_tab")
                            )
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Email Input
                        OutlinedTextField(
                            value = email,
                            onValueChange = {
                                email = it
                                clearNotices()
                            },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_email_input"),
                            label = { Text("Email Address") },
                            placeholder = { Text("example@isoko.bi") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = null,
                                    tint = EmeraldPrimary
                                )
                            },
                            trailingIcon = {
                                if (isEmailValid) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Valid email format",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = onboardingTextFieldColors()
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Password Input
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                clearNotices()
                            },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_password_input"),
                            label = { Text("Password") },
                            placeholder = { Text("Minimum 6 characters") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = EmeraldPrimary
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { isPasswordVisible = !isPasswordVisible },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Toggle Password Visibility",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitAuth() }),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = onboardingTextFieldColors()
                        )

                        // Password Strength Meter during Sign Up
                        AnimatedVisibility(visible = isSignUp && password.isNotEmpty()) {
                            PasswordStrengthMeter(
                                password = password,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        }

                        // Forgot Password Link when signing in
                        AnimatedVisibility(visible = !isSignUp) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                TextButton(
                                    onClick = {
                                        resetEmailInput = email.trim()
                                        resetStatusMessage = null
                                        showForgotPasswordDialog = true
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                ) {
                                    Text(
                                        text = "Forgot password?",
                                        color = EmeraldPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = infoMessage != null) {
                            infoMessage?.let { info ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = EmeraldContainer.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircleOutline,
                                            contentDescription = null,
                                            tint = EmeraldDark,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = info,
                                            color = EmeraldDark,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = errorMessage != null) {
                            errorMessage?.let { err ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFFEF2F2),
                                    border = BorderStroke(1.dp, Color(0xFFF87171)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = Color(0xFFB91C1C),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = err,
                                            color = Color(0xFF991B1B),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = showNotFoundSuggestion) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "No account found for \"${email.trim()}\".",
                                        color = Color(0xFF991B1B),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            isSignUp = true
                                            clearNotices()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EmeraldPrimary,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Create Account Instead", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = showAlreadyExistsSuggestion) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = EmeraldContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.5f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "An account with \"${email.trim()}\" already exists.",
                                        color = EmeraldDark,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = {
                                            isSignUp = false
                                            clearNotices()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EmeraldPrimary,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text("Sign In Instead", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        // Primary Submit CTA
                        Button(
                            onClick = { submitAuth() },
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("auth_submit_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldPrimary,
                                contentColor = Color.White,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color.White,
                                    strokeWidth = 2.5.dp
                                )
                            } else {
                                AnimatedContent(
                                    targetState = isSignUp,
                                    label = "submitLabel"
                                ) { signUpMode ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (signUpMode) "Continue to Profile Setup" else "Sign In & Continue",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                TextButton(
                    onClick = {
                        if (!isLoading) {
                            isSignUp = !isSignUp
                            clearNotices()
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(
                        text = if (isSignUp) "Already have an account? Sign In" else "New to Yaga Isoko? Create an account",
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Secured by encrypted Supabase session authentication",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isSendingReset) showForgotPasswordDialog = false
            },
            title = {
                Text("Reset Password", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Enter your account email address. Supabase accepted the request (HTTP 200). Note: If you do not receive an email, ensure SMTP email delivery is configured in your Supabase Dashboard under Authentication > Providers > Email.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = resetEmailInput,
                        onValueChange = { resetEmailInput = it },
                        label = { Text("Email Address") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            val trimmed = resetEmailInput.trim()
                            if (!isSendingReset && EMAIL_PATTERN.matches(trimmed)) {
                                isSendingReset = true
                                resetStatusMessage = null
                                onSendPasswordReset(trimmed) { success, msg ->
                                    isSendingReset = false
                                    resetStatusMessage = msg
                                }
                            }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (resetStatusMessage != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = resetStatusMessage.orEmpty(),
                            color = if (resetStatusMessage!!.contains("sent", ignoreCase = true)) EmeraldDark else Color(0xFFB91C1C),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = resetEmailInput.trim()
                        if (!EMAIL_PATTERN.matches(trimmed)) {
                            resetStatusMessage = "Please enter a valid email address."
                            return@Button
                        }
                        isSendingReset = true
                        resetStatusMessage = null
                        onSendPasswordReset(trimmed) { success, msg ->
                            isSendingReset = false
                            resetStatusMessage = msg
                        }
                    },
                    enabled = !isSendingReset,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
                ) {
                    if (isSendingReset) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text("Send Reset Link", color = Color.White)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isSendingReset) showForgotPasswordDialog = false },
                    enabled = !isSendingReset
                ) {
                    Text("Close")
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@Composable
private fun AuthModeSegmentTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        label = "tabBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) EmeraldPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tabFg"
    )

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = containerColor,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PasswordStrengthMeter(
    password: String,
    modifier: Modifier = Modifier
) {
    val trimmed = password.trim()
    val score = buildIntScore(trimmed)
    val progress by animateFloatAsState(
        targetValue = when (score) {
            0 -> 0.25f
            1 -> 0.55f
            else -> 1f
        },
        label = "pwStrength"
    )
    val barColor by animateColorAsState(
        targetValue = when (score) {
            0 -> Color(0xFFEF4444)
            1 -> GoldAccent
            else -> EmeraldPrimary
        },
        label = "pwColor"
    )
    val strengthText = when (score) {
        0 -> "Too short (min 6 characters)"
        1 -> "Good password — add symbols or numbers for extra safety"
        else -> "Strong password"
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LinearProgressIndicator(
            progress = { progress },
            color = barColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = strengthText,
            color = if (score == 0) Color(0xFFB91C1C) else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun buildIntScore(pw: String): Int {
    if (pw.length < 6) return 0
    val hasLetter = pw.any { it.isLetter() }
    val hasDigit = pw.any { it.isDigit() }
    val hasSymbol = pw.any { !it.isLetterOrDigit() }
    return if (pw.length >= 8 && hasLetter && (hasDigit || hasSymbol)) 2 else 1
}
