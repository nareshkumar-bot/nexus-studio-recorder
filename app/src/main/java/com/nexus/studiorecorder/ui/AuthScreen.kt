package com.nexus.studiorecorder.ui

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.nexus.studiorecorder.ads.BillingHelper
import com.nexus.studiorecorder.data.AppPrefs
import com.nexus.studiorecorder.data.UserProfile

@Composable
fun AccountTabScreen(
    prefs: AppPrefs, user: UserProfile, isAdFree: Boolean,
    onUserChanged: (UserProfile) -> Unit, onGoogleSignInClick: () -> Unit,
    onSubscribe59Click: () -> Unit, onRestorePurchaseClick: () -> Unit
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val priceText by BillingHelper.localizedPrice.collectAsState()
    var mode by remember { mutableStateOf("login") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var isErr by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp)) {
        Text("Account & Pro", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(14.dp))

        Card(shape = RoundedCornerShape(22.dp), elevation = CardDefaults.cardElevation(4.dp)) {
            Box(Modifier.fillMaxWidth().background(NexusPurpleGradient).padding(18.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WorkspacePremium, null, tint = Color(0xFFFDE047))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isAdFree) "Ad-Free Pro Active" else "Remove All Ads — $priceText", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Free: All recording tools, 2K/4K, Gaming Mode & Trimmer.\nPro ($priceText): 100% Ad-Free experience. Auto-renews monthly via Google Play; cancel anytime.", color = Color(0xFFEDE9FE), fontSize = 11.sp, lineHeight = 16.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isAdFree) {
                            Button(onClick = onSubscribe59Click, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = NexusPurple), shape = RoundedCornerShape(14.dp)) {
                                Text("Upgrade $priceText", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                        TextButton(onClick = onRestorePurchaseClick) { Text("Restore", color = Color.White, fontSize = 12.sp) }
                        TextButton(onClick = { BillingHelper.openManageSubscription(context) }) { Text("Manage", color = Color(0xFFFDE047), fontSize = 12.sp) }
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        if (user.isLoggedIn) {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(2.dp)) {
                Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(68.dp).clip(CircleShape).background(NexusIconTintBg), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Person, null, tint = NexusPurple, modifier = Modifier.size(36.dp))
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(user.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(user.email, fontSize = 13.sp, color = NexusSubtext)
                    Spacer(Modifier.height(6.dp))
                    AssistChip(onClick = {}, label = { Text("Signed in via ${user.provider}") })
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { auth.signOut(); prefs.logout(); onUserChanged(prefs.loadUser()) }, shape = RoundedCornerShape(14.dp)) {
                            Text("Sign Out", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(onClick = { showDeleteConfirm = true }, shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, Color(0xFFEF4444))) {
                            Text("Delete Account", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (mode) { "signup" -> "Create Account"; "forgot" -> "Reset Password"; else -> "Sign In to Nexus" }, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = NexusIndigo)
                    Spacer(Modifier.height(14.dp))
                    if (mode == "signup") {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(10.dp))
                    }
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    if (mode != "forgot") {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true,
                            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = { IconButton(onClick = { showPass = !showPass }) { Icon(if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility, null) } },
                            shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (mode == "login") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { mode = "forgot"; msg = null }) { Text("Forgot Password?", color = NexusPurple, fontSize = 12.sp) }
                    } else Spacer(Modifier.height(12.dp))
                    msg?.let { Text(it, color = if (isErr) Color(0xFFDC2626) else Color(0xFF059669), fontSize = 12.sp); Spacer(Modifier.height(8.dp)) }
                    Button(
                        enabled = !loading,
                        onClick = {
                            if (email.isBlank() || !email.contains("@")) { isErr = true; msg = "Enter a valid email"; return@Button }
                            loading = true; msg = null
                            when (mode) {
                                "forgot" -> auth.sendPasswordResetEmail(email.trim()).addOnCompleteListener { t -> loading = false; isErr = !t.isSuccessful; msg = if (t.isSuccessful) "Reset link sent!" else (t.exception?.message ?: "Failed") }
                                "signup" -> auth.createUserWithEmailAndPassword(email.trim(), password).addOnCompleteListener { t ->
                                    loading = false
                                    if (t.isSuccessful) {
                                        val d = name.ifBlank { email.substringBefore("@") }
                                        t.result.user?.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(d).build())
                                        onUserChanged(prefs.saveUser(d, email.trim(), "Firebase Email"))
                                    } else { isErr = true; msg = t.exception?.message ?: "Signup failed" }
                                }
                                else -> auth.signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener { t ->
                                    loading = false
                                    if (t.isSuccessful) { val u = t.result.user; onUserChanged(prefs.saveUser(u?.displayName ?: email.substringBefore("@"), u?.email ?: email, "Firebase Email")) }
                                    else { isErr = true; msg = t.exception?.message ?: "Login failed" }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NexusPurple)
                    ) { Text(if (loading) "Please wait..." else when (mode) { "signup" -> "Create Account"; "forgot" -> "Send Reset Link"; else -> "Sign In" }, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onGoogleSignInClick, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp)) {
                        Text("G", color = Color(0xFFEA4335), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp); Spacer(Modifier.width(8.dp))
                        Text("Continue with Google", color = NexusIndigo, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(if (mode == "signup") "Already have an account? Sign In" else "New here? Create Account", color = NexusPurple, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clickable { mode = if (mode == "signup") "login" else "signup"; msg = null })
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Account?", fontWeight = FontWeight.Bold) },
            text = { Text("This permanently deletes your Nexus account from Firebase. Your local videos will NOT be deleted.") },
            confirmButton = {
                Button(colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)), onClick = {
                    showDeleteConfirm = false
                    auth.currentUser?.delete()?.addOnCompleteListener { t ->
                        prefs.logout(); onUserChanged(prefs.loadUser())
                        Toast.makeText(context, if (t.isSuccessful) "Account deleted" else "Re-login required to delete account", Toast.LENGTH_LONG).show()
                    } ?: run { prefs.logout(); onUserChanged(prefs.loadUser()) }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }
}
