package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CloudSyncStatus
import com.example.data.model.DevicePinValidator
import com.example.data.model.ShopSession
import com.example.data.model.UserRole
import com.example.ui.components.emeraldAmbientBackdrop
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldVibrant
import com.example.ui.theme.WarningAmber

@Composable
fun PinLoginScreen(
    shopSession: ShopSession,
    needsPinSetup: Boolean,
    syncStatus: CloudSyncStatus,
    onSetupPersonalPin: (String) -> String?,
    onUnlockWithPersonalPin: (String) -> Boolean,
    onSignOutAccount: () -> Unit,
    modifier: Modifier = Modifier
) {
    var enteredPin by remember(needsPinSetup) { mutableStateOf("") }
    var firstSetupPin by remember(needsPinSetup) { mutableStateOf<String?>(null) }
    var errorMessage by remember(needsPinSetup) { mutableStateOf<String?>(null) }

    val maxPinLength = 8

    fun submitPin() {
        val candidate = enteredPin.trim()
        if (needsPinSetup) {
            if (firstSetupPin == null) {
                val err = DevicePinValidator.validateNewPin(candidate)
                if (err != null) {
                    errorMessage = err
                    enteredPin = ""
                    return
                }
                firstSetupPin = candidate
                enteredPin = ""
                errorMessage = null
            } else {
                if (candidate != firstSetupPin) {
                    errorMessage = "الرمزان غير متطابقين، أعد تعيين الرمز من البداية"
                    firstSetupPin = null
                    enteredPin = ""
                    return
                }
                val err = onSetupPersonalPin(candidate)
                if (err != null) {
                    errorMessage = err
                    firstSetupPin = null
                    enteredPin = ""
                } else {
                    errorMessage = null
                }
            }
        } else {
            if (candidate.length < 4) {
                errorMessage = "أدخل رمز قفل الجهاز (4 أرقام على الأقل)"
                return
            }
            val unlocked = onUnlockWithPersonalPin(candidate)
            if (!unlocked) {
                errorMessage = "رمز قفل الجهاز غير صحيح لهذا الحساب"
                enteredPin = ""
            } else {
                errorMessage = null
            }
        }
    }

    fun appendDigit(digit: String) {
        if (enteredPin.length >= maxPinLength) return
        errorMessage = null
        enteredPin += digit
    }

    val headerSubtitle = when {
        needsPinSetup && firstSetupPin == null -> "الخطوة 1 من 2: عيّن رمز قفل خاص بجهازك"
        needsPinSetup -> "الخطوة 2 من 2: أعد إدخال الرمز للتأكيد"
        else -> "أدخل رمز قفل الجهاز الخاص بحسابك للمتابعة"
    }

    val cardPrompt = when {
        needsPinSetup && firstSetupPin == null -> "تعيين رمز قفل الجهاز (4 إلى 8 أرقام)"
        needsPinSetup -> "تأكيد رمز قفل الجهاز"
        else -> "فتح قفل الجهاز"
    }

    val submitButtonLabel = when {
        needsPinSetup && firstSetupPin == null -> "متابعة للتأكيد"
        needsPinSetup -> "حفظ رمز القفل والدخول"
        else -> "فتح القفل"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .emeraldAmbientBackdrop()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Brand, Fixed Role & Account Header
            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 4.dp,
                color = EmeraldPrimary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(EmeraldDeep, EmeraldPrimary, EmeraldVibrant)
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = Color.White,
                            shape = CircleShape,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Storefront,
                                    contentDescription = shopSession.shopName,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = shopSession.shopName,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                        }
                    }

                    // Verified Fixed Role Badge (Server-authoritative — PIN never switches roles)
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier.testTag("pin_verified_role_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (shopSession.role == UserRole.MANAGER) {
                                    Icons.Filled.AdminPanelSettings
                                } else {
                                    Icons.Filled.Person
                                },
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${shopSession.role.arabicTitle} • ${shopSession.email}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (syncStatus == CloudSyncStatus.OFFLINE) {
                                Icons.Filled.CloudOff
                            } else {
                                Icons.Filled.CloudDone
                            },
                            contentDescription = null,
                            tint = if (syncStatus == CloudSyncStatus.OFFLINE) com.example.ui.theme.BrandOrange else Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = syncStatus.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1
                        )
                    }
                }
            }

            // Local Device PIN Keypad Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = cardPrompt,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (needsPinSetup && firstSetupPin == null) {
                        Text(
                            text = "اختر رمزاً شخصياً قوياً (الرموز الافتراضية مثل 1111 أو 2222 أو 1234 غير مسموحة).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    // PIN Dots Row
                    val dotCount = maxOf(4, enteredPin.length)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("pin_dots_indicator")
                    ) {
                        repeat(dotCount) { index ->
                            val filled = index < enteredPin.length
                            Box(
                                modifier = Modifier
                                    .size(if (filled) 16.dp else 14.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (filled) EmeraldPrimary
                                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                                    )
                            )
                        }
                    }

                    AnimatedVisibility(visible = errorMessage != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Numeric Keypad
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9")
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rows.forEach { rowDigits ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowDigits.forEach { digit ->
                                    PinKeypadDigitButton(
                                        digit = digit,
                                        onClick = { appendDigit(digit) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                onClick = {
                                    enteredPin = ""
                                    errorMessage = null
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .testTag("pin_clear_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "مسح",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            PinKeypadDigitButton(
                                digit = "0",
                                onClick = { appendDigit("0") },
                                modifier = Modifier.weight(1f)
                            )

                            Surface(
                                onClick = {
                                    if (enteredPin.isNotEmpty()) {
                                        enteredPin = enteredPin.dropLast(1)
                                        errorMessage = null
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 56.dp)
                                    .testTag("pin_backspace_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = "حذف رقم",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = { submitPin() },
                        enabled = enteredPin.length >= 4,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("pin_submit_button")
                    ) {
                        Text(
                            text = submitButtonLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    if (needsPinSetup && firstSetupPin != null) {
                        TextButton(
                            onClick = {
                                firstSetupPin = null
                                enteredPin = ""
                                errorMessage = null
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("تغيير الرمز الأول")
                        }
                    }
                }
            }

            // Security Guarantee Notice
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "رمز القفل محلي لحماية جهازك فقط ولا يغير صلاحياتك. صلاحية حسابك (${shopSession.role.arabicTitle}) مرتبطة بحسابك السحابي مباشرة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            TextButton(
                onClick = onSignOutAccount,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("switch_store_account_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Logout,
                        contentDescription = null,
                        tint = WarningAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "تسجيل الخروج وتبديل الحساب",
                        style = MaterialTheme.typography.labelLarge,
                        color = WarningAmber
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PinKeypadDigitButton(
    digit: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = modifier
            .heightIn(min = 56.dp)
            .testTag("pin_key_$digit")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
