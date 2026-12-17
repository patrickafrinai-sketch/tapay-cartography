package bi.tapay.platform.cartography.ui

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import bi.tapay.platform.cartography.CartoVM
import bi.tapay.platform.cartography.R
import bi.tapay.platform.cartography.data.AuthSessionStore
import bi.tapay.platform.cartography.data.PassphraseProvider
import java.util.UUID

// ═══════════════════════════════════════════════════════════════════
// PALETTE TAPAY & MODÈLES D'AUTHENTIFICATION
// ═══════════════════════════════════════════════════════════════════
private val TapayNavy = Color(0xFF0D1B2A)
private val TapayNavyLight = Color(0xFF1B263B)
private val TapayOrange = Color(0xFFFF9800)
private val TapayTextGray = Color(0xFFB0BEC5)

private const val DEFAULT_ROLE = "CUSTOMER"

data class UserProfile(
    val id: String,
    val fullName: String,
    val country: String,
    val phone: String,
    val email: String?,
    val gender: String,
    val address: String,
    val extra1: String?,
    val extra2: String?
)

private val LANGS = listOf(
    "rn" to "Kirundi",
    "fr" to "Français",
    "en" to "English",
    "sw" to "Kiswahili"
)

// Stockage du profil et des préférences d'affichage (le PIN haché est géré par AuthSessionStore)
private class AuthPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "tapay_carto_session_prefs",
        Context.MODE_PRIVATE
    )

    fun loadProfile(): UserProfile? {
        val id = prefs.getString("id", null) ?: return null
        return UserProfile(
            id = id,
            fullName = prefs.getString("fullName", "") ?: "",
            country = prefs.getString("country", "Burundi") ?: "Burundi",
            phone = prefs.getString("phone", "") ?: "",
            email = prefs.getString("email", null),
            gender = prefs.getString("gender", "M") ?: "M",
            address = prefs.getString("address", "") ?: "",
            extra1 = prefs.getString("extra1", null),
            extra2 = prefs.getString("extra2", null)
        )
    }

    fun saveProfile(profile: UserProfile) {
        prefs.edit()
            .putString("id", profile.id)
            .putString("role", DEFAULT_ROLE)
            .putString("fullName", profile.fullName)
            .putString("country", profile.country)
            .putString("phone", profile.phone)
            .putString("email", profile.email)
            .putString("gender", profile.gender)
            .putString("address", profile.address)
            .putString("extra1", profile.extra1)
            .putString("extra2", profile.extra2)
            .apply()
    }

    fun loadLang(): String = prefs.getString("lang", "fr") ?: "fr"

    fun saveLang(lang: String) {
        prefs.edit().putString("lang", lang).apply()
    }
}

// ═══════════════════════════════════════════════════════════════════
// POINT D'ENTRÉE PRINCIPAL (CARTO ROOT)
// ═══════════════════════════════════════════════════════════════════
@Composable
fun CartoRoot(vm: CartoVM) {
    val context = LocalContext.current
    val authPrefs = remember { AuthPrefs(context) }
    val sessionStore = remember {
        AuthSessionStore(context, PassphraseProvider(context))
    }

    // Toujours false au démarrage : la session doit être déverrouillée par PIN
    var authenticated by remember { mutableStateOf(false) }
    var registeredProfile by remember { mutableStateOf(authPrefs.loadProfile()) }
    var hasPinConfigured by remember { mutableStateOf(sessionStore.hasRegisteredPin()) }
    var lang by remember { mutableStateOf(authPrefs.loadLang()) }
    var sessionEpoch by remember { mutableIntStateOf(0) }
    var infoBanner by remember { mutableStateOf<String?>(null) }

    if (!authenticated) {
        CartoAuthScreen(
            lang = lang,
            onLangChange = {
                lang = it
                authPrefs.saveLang(it)
            },
            profile = registeredProfile,
            hasPinConfigured = hasPinConfigured,
            sessionStore = sessionStore,
            infoMessage = infoBanner,
            sessionEpoch = sessionEpoch,
            onClearInfo = { infoBanner = null },
            onRegisterSuccess = { newProfile, pin ->
                authPrefs.saveProfile(newProfile)
                sessionStore.registerPin(pin)
                registeredProfile = newProfile
                hasPinConfigured = true
                authenticated = false
                infoBanner = "Compte créé pour ${newProfile.fullName}. Connectez-vous avec votre PIN."
            },
            onLoginSuccess = {
                infoBanner = null
                vm.onSessionUnlocked()
                authenticated = true
            },
            onResetPinSuccess = { newPin ->
                sessionStore.registerPin(newPin)
                hasPinConfigured = true
                infoBanner = "PIN mis à jour. Saisissez votre nouveau PIN."
            }
        )
    } else {
        CartoMain(
            vm = vm,
            onLogout = {
                sessionStore.lock()
                vm.onSessionLocked()
                authenticated = false
                infoBanner = null
                sessionEpoch++
            }
        )
    }
}

// ═══════════════════════════════════════════════════════════════════
// ÉCRAN D'AUTHENTIFICATION (INSCRIPTION UNIQUEMENT AU 1ER LANCEMENT)
// ═══════════════════════════════════════════════════════════════════
@Composable
private fun CartoAuthScreen(
    lang: String,
    onLangChange: (String) -> Unit,
    profile: UserProfile?,
    hasPinConfigured: Boolean,
    sessionStore: AuthSessionStore,
    infoMessage: String?,
    sessionEpoch: Int,
    onClearInfo: () -> Unit,
    onRegisterSuccess: (UserProfile, String) -> Unit,
    onLoginSuccess: () -> Unit,
    onResetPinSuccess: (String) -> Unit
) {
    val hasAccount = profile != null && hasPinConfigured
    var showOptions by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(colors = listOf(TapayNavy, TapayNavyLight)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.1f))
                        .clickable { showOptions = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Options",
                        tint = TapayOrange,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.15f))

            Box(
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .shadow(elevation = 8.dp, shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.logo),
                    contentDescription = "TAPAY",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            var visible by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { visible = true }

            val infiniteTransition = rememberInfiniteTransition(label = "pulse")
            val scale by infiniteTransition.animateFloat(
                initialValue = 1f,
                targetValue = 1.05f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "scale"
            )
            val color by animateColorAsState(
                targetValue = TapayOrange,
                animationSpec = infiniteRepeatable(
                    animation = tween(1500, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "color"
            )

            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(animationSpec = tween(800)) + slideInVertically(
                    initialOffsetY = { it / 2 },
                    animationSpec = tween(800, easing = FastOutSlowInEasing)
                )
            ) {
                Text(
                    text = "TaPay",
                    color = color,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp,
                    modifier = Modifier.scale(scale)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (hasAccount) "Entrez votre code PIN (6 chiffres)" else "Créez votre compte (première installation)",
                color = TapayTextGray,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )

            infoMessage?.let { msg ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    color = TapayOrange,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (hasAccount) {
                Box(modifier = Modifier.weight(1f)) {
                    CartoLoginForm(
                        sessionStore = sessionStore,
                        sessionEpoch = sessionEpoch,
                        onSuccess = onLoginSuccess,
                        onResetPinSuccess = onResetPinSuccess
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .background(TapayNavyLight.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CartoRegisterForm(
                        onRegistered = { newProfile, pin ->
                            onClearInfo()
                            onRegisterSuccess(newProfile, pin)
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (showOptions) {
            CartoOptionsModal(
                lang = lang,
                onLangChange = onLangChange,
                onDismiss = { showOptions = false }
            )
        }
    }
}

// ═══════════════════════════════════════════════════════════════════
// MODAL D'OPTIONS (LANGUE UNIQUEMENT)
// ═══════════════════════════════════════════════════════════════════
@Composable
private fun CartoOptionsModal(
    lang: String,
    onLangChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = TapayNavyLight,
            border = BorderStroke(1.dp, TapayOrange.copy(alpha = 0.3f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Text("Options", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Langue", color = TapayOrange, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LANGS.take(2).forEach { (code, label) ->
                            LangChip(label, lang == code) { onLangChange(code) }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LANGS.drop(2).forEach { (code, label) ->
                            LangChip(label, lang == code) { onLangChange(code) }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = TapayOrange)
                ) {
                    Text("OK", color = TapayNavy, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LangChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) TapayOrange else Color.White.copy(alpha = 0.1f),
        border = if (selected) null else BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = if (selected) TapayNavy else Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

// ═══════════════════════════════════════════════════════════════════
// FORMULAIRE DE CONNEXION PAR PIN (6 CHIFFRES)
// ═══════════════════════════════════════════════════════════════════
@Composable
private fun CartoLoginForm(
    sessionStore: AuthSessionStore,
    sessionEpoch: Int,
    onSuccess: () -> Unit,
    onResetPinSuccess: (String) -> Unit
) {
    var pin by remember(sessionEpoch) { mutableStateOf("") }
    var robot by remember(sessionEpoch) { mutableStateOf(false) }
    var err by remember(sessionEpoch) { mutableStateOf<String?>(null) }
    var forgot by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            repeat(6) { index ->
                Box(
                    Modifier
                        .padding(horizontal = 6.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (index < pin.length) TapayOrange else Color.White.copy(alpha = 0.2f))
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("${pin.length} / 6 chiffres", color = TapayTextGray, fontSize = 12.sp, letterSpacing = 1.sp)

        Spacer(Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .clip(RoundedCornerShape(10.dp))
                .clickable { robot = !robot }
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (robot) TapayOrange else Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                if (robot) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = TapayNavy, modifier = Modifier.size(13.dp))
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text("Je ne suis pas un robot", color = Color.White, fontSize = 12.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))

        LaunchedEffect(pin) {
            if (pin.length == 6) {
                if (sessionStore.unlockWithPin(pin)) {
                    err = null
                    pin = ""
                    onSuccess()
                } else {
                    err = "Code PIN incorrect."
                    pin = ""
                }
            }
        }

        val keys = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "BACKSPACE")
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            keys.forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    row.forEach { key ->
                        when (key) {
                            "BACKSPACE" -> {
                                Box(
                                    Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (robot) 0.05f else 0.02f))
                                        .clickable(enabled = robot) {
                                            if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Backspace,
                                        contentDescription = "Supprimer",
                                        tint = if (robot) TapayTextGray else TapayTextGray.copy(alpha = 0.3f),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            "" -> Spacer(Modifier.size(64.dp))
                            else -> {
                                Box(
                                    Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (robot) 0.08f else 0.02f))
                                        .clickable(enabled = robot) {
                                            if (pin.length < 6) pin += key
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = key,
                                        color = if (robot) Color.White else Color.White.copy(alpha = 0.3f),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        err?.let {
            Text(it, color = Color(0xFFEF4444), fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
        }

        TextButton(onClick = { forgot = true }, modifier = Modifier.padding(bottom = 8.dp)) {
            Text("Code PIN oublié ?", color = TapayTextGray, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        if (forgot) {
            AlertDialog(
                onDismissRequest = { forgot = false },
                containerColor = TapayNavyLight,
                title = { Text("Réinitialiser le PIN", color = Color.White) },
                text = {
                    var newPin by remember { mutableStateOf("") }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { newPin = it.filter(Char::isDigit).take(6) },
                            singleLine = true,
                            label = { Text("Nouveau PIN (6 chiffres)") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                        )
                        TextButton(onClick = {
                            if (newPin.length == 6) {
                                onResetPinSuccess(newPin)
                                forgot = false
                            }
                        }) {
                            Text("Valider le nouveau PIN", color = TapayOrange)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { forgot = false }) {
                        Text("Fermer", color = TapayTextGray)
                    }
                }
            )
        }

        Spacer(modifier = Modifier.weight(1f))
    }
}

// ═══════════════════════════════════════════════════════════════════
// FORMULAIRE DE CRÉATION DE COMPTE (PREMIÈRE INSTALLATION)
// ═══════════════════════════════════════════════════════════════════
@Composable
private fun CartoRegisterForm(
    onRegistered: (UserProfile, String) -> Unit
) {
    val vals = remember { mutableStateMapOf("country" to "Burundi", "address" to "") }
    var gender by remember { mutableStateOf("M") }
    var citizen by remember { mutableStateOf("CNI") }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var terms by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    val countryOptions = remember { listOf("Burundi", "Rwanda", "Tanzanie", "RDC", "Ouganda") }
    val genderOptions = remember { listOf("Homme", "Femme") }
    val citizenOptions = remember { listOf("CNI", "Passport", "Autre") }

    AuthField(vals["full_name"] ?: "", { vals["full_name"] = it }, "Nom complet", icon = Icons.Filled.Person)
    AuthDropdown("Pays", vals["country"] ?: "Burundi", countryOptions) { vals["country"] = it }
    AuthField(vals["phone"] ?: "", { vals["phone"] = it }, "Téléphone", num = true, icon = Icons.Filled.Phone)
    AuthField(vals["email_opt"] ?: "", { vals["email_opt"] = it }, "Email (optionnel)", icon = Icons.Filled.Email)

    AuthDropdown("Genre", if (gender == "M") "Homme" else "Femme", genderOptions) {
        gender = if (it == "Homme") "M" else "F"
    }

    AuthDropdown("Type de pièce", citizen, citizenOptions) { citizen = it }
    AuthField(vals["citizen_no"] ?: "", { vals["citizen_no"] = it }, "Numéro de pièce", icon = Icons.Filled.Badge)
    AuthField(vals["address"] ?: "", { vals["address"] = it }, "Adresse", icon = Icons.Filled.Place)

    AuthField(
        value = pin,
        onValue = { pin = it.filter(Char::isDigit).take(6) },
        label = "Code PIN (6 chiffres)",
        num = true,
        secret = true,
        icon = Icons.Filled.Payments
    )
    AuthField(
        value = pin2,
        onValue = { pin2 = it.filter(Char::isDigit).take(6) },
        label = "Confirmer le code PIN",
        num = true,
        secret = true,
        icon = Icons.Filled.Payments
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { terms = !terms },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = terms,
            onCheckedChange = { terms = it },
            colors = CheckboxDefaults.colors(
                checkedColor = TapayOrange,
                uncheckedColor = TapayTextGray,
                checkmarkColor = TapayNavy
            )
        )
        Text(
            text = "J'accepte les conditions d'utilisation et la liaison à cet appareil.",
            color = TapayTextGray,
            fontSize = 12.sp
        )
    }

    err?.let {
        Text(text = it, color = Color(0xFFEF4444), fontSize = 12.sp)
    }

    Button(
        onClick = {
            val fullName = (vals["full_name"] ?: "").trim()
            val phone = (vals["phone"] ?: "").trim()
            val address = (vals["address"] ?: "").trim()
            val email = (vals["email_opt"] ?: "").trim().ifBlank { null }

            when {
                fullName.isBlank() -> err = "Veuillez saisir votre nom complet."
                phone.isBlank() -> err = "Veuillez saisir votre numéro de téléphone."
                pin.length != 6 -> err = "Le code PIN doit contenir exactement 6 chiffres."
                pin != pin2 -> err = "Les deux codes PIN ne correspondent pas."
                !terms -> err = "Veuillez accepter les conditions pour continuer."
                else -> {
                    err = null
                    onRegistered(
                        UserProfile(
                            id = UUID.randomUUID().toString(),
                            fullName = fullName,
                            country = vals["country"] ?: "Burundi",
                            phone = phone,
                            email = email,
                            gender = gender,
                            address = address,
                            extra1 = citizen,
                            extra2 = (vals["citizen_no"] ?: "").trim().ifBlank { null }
                        ),
                        pin
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = TapayOrange)
    ) {
        Text("Créer le compte", color = TapayNavy, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun AuthField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    num: Boolean = false,
    secret: Boolean = false,
    icon: ImageVector
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label, color = TapayTextGray, fontSize = 13.sp) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = TapayOrange) },
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (num) KeyboardType.Number else KeyboardType.Text
        ),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = TapayOrange,
            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
            cursorColor = TapayOrange
        )
    )
}

@Composable
private fun AuthDropdown(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { expanded = true },
            enabled = false,
            singleLine = true,
            label = { Text(label, color = TapayTextGray, fontSize = 13.sp) },
            trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = TapayOrange) },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = Color.White,
                disabledBorderColor = Color.White.copy(alpha = 0.25f),
                disabledLabelColor = TapayTextGray
            )
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = TapayNavyLight
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt, color = Color.White) },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CartoMain(
    vm: CartoVM,
    onLogout: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(vm.msg) {
        vm.msg?.let { message ->
            snackbarHostState.showSnackbar(message)
            vm.msg = null
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TAPAY Cartography", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TapayNavy,
                    titleContentColor = Color.White
                )
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Route, contentDescription = "Lignes") },
                    label = { Text("Lignes") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.Place, contentDescription = "Arrêts") },
                    label = { Text("Arrêts") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Payments, contentDescription = "Échange") },
                    label = { Text("Échange") }
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Filled.Info, contentDescription = "Aide") },
                    label = { Text("Aide") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (tab) {
                0 -> RoutesScreen(vm = vm, openStops = { tab = 1 })
                1 -> StopsScreen(vm = vm)
                2 -> ExchangeScreen(vm = vm)
                3 -> HelpScreen(vm = vm, onLogout = onLogout)
            }
        }
    }
}
