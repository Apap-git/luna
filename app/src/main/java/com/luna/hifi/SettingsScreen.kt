package com.luna.hifi

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SettingsBg: Color get() = LunaPalette.background
private val SettingsPanel: Color get() = LunaPalette.panel
private val SettingsAccent = LunaAccent
private val SettingsMuted = Color(0xFF929BA8)

@Composable
fun SettingsScreen(context: android.content.Context) {
    val preferences = remember { AppPreferences(context) }
    var profileName by remember { mutableStateOf(preferences.localProfileName) }
    var quality by remember { mutableStateOf(preferences.quality) }
    var includeJamendo by remember { mutableStateOf(preferences.includeJamendo) }
    var includeArchive by remember { mutableStateOf(preferences.includeInternetArchive) }
    var includeWikimedia by remember { mutableStateOf(preferences.includeWikimedia) }
    var includeAudius by remember { mutableStateOf(preferences.includeAudius) }
    var includeCcMixter by remember { mutableStateOf(preferences.includeCcMixter) }
    var jamendoClientId by remember { mutableStateOf(preferences.customJamendoClientId) }
    var audioLabEnabled by remember { mutableStateOf(preferences.audioLabEnabled) }
    val cloud = remember { SupabaseCloudSync(context) }
    var projectUrl by remember { mutableStateOf(cloud.projectUrl()) }
    var anonKey by remember { mutableStateOf(cloud.anonKey()) }
    var email by remember { mutableStateOf(cloud.account()?.email.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var cloudAccount by remember { mutableStateOf(cloud.account()) }
    var cloudBusy by remember { mutableStateOf(false) }
    var cloudMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun runCloudAction(action: suspend () -> String) {
        scope.launch {
            cloudBusy = true
            cloudMessage = null
            try {
                cloudMessage = withContext(Dispatchers.IO) { action() }
                cloudAccount = cloud.account()
                profileName = preferences.localProfileName
                quality = preferences.quality
                includeJamendo = preferences.includeJamendo
                includeArchive = preferences.includeInternetArchive
                includeWikimedia = preferences.includeWikimedia
                includeAudius = preferences.includeAudius
                includeCcMixter = preferences.includeCcMixter
                audioLabEnabled = preferences.audioLabEnabled
            }
            catch (e: Exception) { cloudMessage = e.message ?: "Ошибка облачного аккаунта." }
            finally { cloudBusy = false }
        }
    }

    Column(
        Modifier.fillMaxSize().background(SettingsBg).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("SETTINGS", color = SettingsMuted, fontSize = 10.sp, letterSpacing = 2.sp)
        Text("Настроим LUNA под тебя", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)

        SettingsCard {
            Text("ЭКРАН", color = SettingsMuted, fontSize = 10.sp, letterSpacing = 1.3.sp)
            SourceSwitch(
                "Глубокий чёрный (AMOLED)",
                "Чистый чёрный фон: пиксели на нём выключены. Цветное свечение в плеере тоже гаснет.",
                LunaPalette.amoled
            ) {
                LunaPalette.amoled = it
                preferences.amoledBlack = it
            }
        }

        SettingsCard {
            Text("КАЧЕСТВО ЗВУКА", color = SettingsMuted, fontSize = 10.sp, letterSpacing = 1.3.sp)
            Text("Как выбирать формат при воспроизведении", color = Color.White, fontSize = 13.sp)
            listOf(
                AppPreferences.Quality.ASK_EACH_TIME to "Спрашивать каждый раз",
                AppPreferences.Quality.FLAC_WHEN_AVAILABLE to "FLAC, когда доступен",
                AppPreferences.Quality.SOURCE_BEST_AVAILABLE to "Лучшее качество источника"
            ).forEach { (option, label) ->
                Button(
                    onClick = { quality = option; preferences.quality = option },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (quality == option) SettingsAccent else LunaPalette.panelLight,
                        contentColor = if (quality == option) SettingsBg else Color.White
                    )
                ) { Text(label) }
            }
            Text("LUNA не превращает MP3 в FLAC: формат отображается только тогда, когда его реально отдаёт источник.", color = SettingsMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }

        SettingsCard {
            Text("ИСТОЧНИКИ МУЗЫКИ", color = SettingsMuted, fontSize = 10.sp, letterSpacing = 1.3.sp)
            Text("Включены все подключённые каталоги. Это не означает буквально весь интернет: каждый сайт требует собственного API и разрешений.", color = SettingsMuted, fontSize = 11.sp, lineHeight = 15.sp)
            SourceSwitch("Jamendo", "Независимые исполнители; использует встроенный ключ или свой client_id", includeJamendo) {
                includeJamendo = it; preferences.includeJamendo = it
            }
            SourceSwitch("Audius", "Открытая музыкальная платформа без ключа API", includeAudius) {
                includeAudius = it; preferences.includeAudius = it
            }
            SourceSwitch("ccMixter", "Ремиксы и треки под лицензией Creative Commons", includeCcMixter) {
                includeCcMixter = it; preferences.includeCcMixter = it
            }
            SourceSwitch("Internet Archive", "Архивные записи с заявленной CC / Public Domain лицензией", includeArchive) {
                includeArchive = it; preferences.includeInternetArchive = it
            }
            SourceSwitch("Wikimedia Commons", "Аудиофайлы с распознанной открытой лицензией", includeWikimedia) {
                includeWikimedia = it; preferences.includeWikimedia = it
            }
            OutlinedTextField(
                value = jamendoClientId,
                onValueChange = { jamendoClientId = it; preferences.customJamendoClientId = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Свой Jamendo client_id (необязательно)") },
                singleLine = true
            )
        }

        SettingsCard {
            Text("АККАУНТ", color = SettingsMuted, fontSize = 10.sp, letterSpacing = 1.3.sp)
            Text("Гибридный режим · локально + облако", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = profileName,
                onValueChange = { profileName = it; preferences.localProfileName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Имя локального профиля") },
                singleLine = true
            )
            Text("SUPABASE CLOUD", color = SettingsMuted, fontSize = 10.sp, letterSpacing = 1.2.sp)
            OutlinedTextField(
                value = projectUrl,
                onValueChange = { projectUrl = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Project URL (https://…supabase.co)") },
                singleLine = true
            )
            OutlinedTextField(
                value = anonKey,
                onValueChange = { anonKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Publishable / anon key") },
                singleLine = true
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Email") },
                singleLine = true
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Пароль") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation()
            )
            Text(
                cloudAccount?.let { "Выполнен вход: ${it.email ?: it.userId}" } ?: "Не выполнен вход в облако",
                color = if (cloudAccount != null) SettingsAccent else SettingsMuted,
                fontSize = 11.sp
            )
            Button(
                enabled = !cloudBusy && email.isNotBlank() && password.isNotBlank(),
                onClick = {
                    runCloudAction {
                        cloud.saveProject(projectUrl, anonKey)
                        cloud.signIn(email, password)
                        "Вход выполнен. Локальная библиотека остаётся на телефоне."
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = SettingsAccent, contentColor = SettingsBg)
            ) { Text(if (cloudBusy) "Подключение…" else "ВОЙТИ") }
            OutlinedButton(
                enabled = !cloudBusy && email.isNotBlank() && password.length >= 8,
                onClick = {
                    runCloudAction {
                        cloud.saveProject(projectUrl, anonKey)
                        cloud.signUp(email, password)
                        "Аккаунт создан. Проверь почту, если Supabase запросил подтверждение."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("СОЗДАТЬ АККАУНТ") }
            Button(
                enabled = !cloudBusy && cloudAccount != null,
                onClick = {
                    runCloudAction {
                        cloud.saveProject(projectUrl, anonKey)
                        cloud.sync(preferences)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF28313D), contentColor = Color.White)
            ) { Text(if (cloudBusy) "Синхронизация…" else "СИНХРОНИЗИРОВАТЬ НАСТРОЙКИ") }
            OutlinedButton(
                enabled = cloudAccount != null && !cloudBusy,
                onClick = {
                    runCloudAction {
                        cloud.signOut()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("ВЫЙТИ ИЗ ОБЛАКА") }
            cloudMessage?.let { Text(it, color = SettingsMuted, fontSize = 11.sp, lineHeight = 15.sp) }
            Text("Токены сессии шифруются ключом Android Keystore. Синхронизируются настройки профиля, качество и источники; аудиофайлы и история прослушивания не загружаются. Для включения таблицы выполни SQL из файла backend/supabase_schema.sql в Supabase SQL Editor.", color = SettingsMuted, fontSize = 11.sp, lineHeight = 16.sp)
        }

        SettingsCard {
            Text("AUDIO LAB", color = SettingsMuted, fontSize = 10.sp, letterSpacing = 1.3.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Включить Audio Lab", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Эквалайзер, спектр и параметры потока", color = SettingsMuted, fontSize = 11.sp)
                }
                Switch(checked = audioLabEnabled, onCheckedChange = {
                    audioLabEnabled = it; preferences.audioLabEnabled = it
                })
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().background(SettingsPanel, RoundedCornerShape(18.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) { content() }
}

@Composable
private fun SourceSwitch(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = SettingsMuted, fontSize = 10.sp, lineHeight = 13.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
