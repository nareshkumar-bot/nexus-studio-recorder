package com.nexus.studiorecorder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexus.studiorecorder.data.AppPrefs
import com.nexus.studiorecorder.data.UserProfile

@Composable
fun AuthScreen(prefs: AppPrefs, onAuthSuccess: (UserProfile) -> Unit) {
    var mode by remember { mutableStateOf("login") } // login, signup, forgot
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(false) }
    var showGoogleDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(16.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(NexusPurpleGradient),
            contentAlignment = Alignment.Center
        ) {
            Text("N", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
        }
        Spacer(Modifier.height(14.dp))
        Text("NEXUS", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = NexusIndigo, letterSpacing = 2.sp)
        Text("STUDIO RECORDER", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = NexusPurple, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(28.dp))

        Text(
            text = when (mode) {
                "signup" -> "Create Account"
                "forgot" -> "Reset Password"
                else -> "Welcome Back"
            },
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = NexusIndigo
        )
        Spacer(Modifier.height(18.dp))

        if (mode == "signup") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full Name") },
                leadingIcon = { Icon(Icons.Default.Person, null, tint = NexusPurple) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
        OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text("Email Address") },
            leadingIcon = { Icon(Icons.Default.Email, null, tint = NexusPurple) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(if (mode == "forgot") "New Password" else "Password") },
            leadingIcon = { Icon(Icons.Default.Lock, null, tint = NexusPurple) },
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, tint = NexusSubtext)
                }
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (mode == "login") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { mode = "forgot"; message = null }) {
                    Text("Forgot Password?", color = NexusPurple, fontSize = 13.sp)
                }
            }
        } else {
            Spacer(Modifier.height(16.dp))
        }

        message?.let {
            Text(it, color = if (isError) Color(0xFFDC2626) else Color(0xFF059669), fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
        }

        Button(
            onClick = {
                if (email.isBlank() || !email.contains("@")) {
                    isError = true; message = "Please enter a valid email address"; return@Button
                }
                if (password.length < 4) {
                    isError = true; message = "Password must be at least 4 characters"; return@Button
                }
                when (mode) {
                    "signup" -> onAuthSuccess(prefs.registerUser(name, email, password))
                    "forgot" -> {
                        prefs.resetPassword(email, password)
                        isError = false; message = "Password updated! You can sign in now."; mode = "login"
                    }
                    else -> {
                        val (ok, msg) = prefs.loginUser(email, password)
                        if (ok) onAuthSuccess(prefs.loadUser()) else { isError = true; message = msg }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusPurple)
        ) {
            Text(
                text = when (mode) { "signup" -> "Create Account"; "forgot" -> "Update Password"; else -> "Sign In" },
                fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { showGoogleDialog = true },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
        ) {
            Text("G", color = Color(0xFFEA4335), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
            Spacer(Modifier.width(10.dp))
            Text("Continue with Google", color = NexusIndigo, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (mode == "signup") "Already have an account? " else "Don't have an account? ", color = NexusSubtext, fontSize = 14.sp)
            Text(
                text = if (mode == "signup") "Sign In" else "Create Account",
                color = NexusPurple, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                modifier = Modifier.clickable { mode = if (mode == "signup") "login" else "signup"; message = null }
            )
        }
    }

    if (showGoogleDialog) {
        var gName by remember { mutableStateOf("Nexus Creator") }
        var gEmail by remember { mutableStateOf("creator@gmail.com") }
        AlertDialog(
            onDismissRequest = { showGoogleDialog = false },
            title = { Text("Google Sign-In", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(value = gName, onValueChange = { gName = it }, label = { Text("Name") }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = gEmail, onValueChange = { gEmail = it }, label = { Text("Gmail") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    showGoogleDialog = false
                    onAuthSuccess(prefs.loginWithGoogle(gName.ifBlank { "Google User" }, gEmail.ifBlank { "user@gmail.com" }))
                }) { Text("Continue") }
            },
            dismissButton = { TextButton(onClick = { showGoogleDialog = false }) { Text("Cancel") } }
        )
    }
}
