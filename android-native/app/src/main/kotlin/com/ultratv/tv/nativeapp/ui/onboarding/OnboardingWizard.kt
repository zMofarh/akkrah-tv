package com.ultratv.tv.nativeapp.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ultratv.tv.nativeapp.data.config.AkkrahRemoteConfig
import com.ultratv.tv.nativeapp.data.db.ChannelDao
import com.ultratv.tv.nativeapp.data.db.MovieDao
import com.ultratv.tv.nativeapp.data.db.SeriesDao
import com.ultratv.tv.nativeapp.data.prefs.UserPreferencesStore
import com.ultratv.tv.nativeapp.data.repo.ProviderRepository
import com.ultratv.tv.nativeapp.data.repo.SyncStatusBus
import com.ultratv.tv.nativeapp.data.repo.atMostEvery
import com.ultratv.tv.nativeapp.ui.design.FocusSurface
import com.ultratv.tv.nativeapp.ui.design.LogoMark
import com.ultratv.tv.nativeapp.ui.design.Sora
import com.ultratv.tv.nativeapp.ui.design.Text
import com.ultratv.tv.nativeapp.ui.design.Ux
import com.ultratv.tv.nativeapp.ui.startup.catchWithFallback
import com.ultratv.tv.nativeapp.ui.startup.markStartup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Show onboarding login when onboarding has not been completed or no active account exists. */
internal fun shouldShowOnboarding(hasSeenOnboarding: Boolean, providerCount: Int, started: Boolean = false): Boolean =
    !hasSeenOnboarding && (providerCount == 0 || started)

data class SourceSummary(val name: String, val kind: String, val channels: Int, val movies: Int, val series: Int)

internal enum class SourceOption { XTREAM, STALKER, M3U_URL, M3U_FILE, CLOUD, PHONE }

internal fun sourceOptions(touch: Boolean): List<SourceOption> = buildList {
    add(SourceOption.XTREAM); add(SourceOption.STALKER); add(SourceOption.M3U_URL); add(SourceOption.M3U_FILE); add(SourceOption.CLOUD)
    if (!touch) add(SourceOption.PHONE)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val prefs: UserPreferencesStore,
    private val provider: ProviderRepository,
    private val channelDao: ChannelDao,
    private val movieDao: MovieDao,
    private val seriesDao: SeriesDao,
    private val sync: com.ultratv.tv.nativeapp.data.sync.SyncCoordinator,
    bus: SyncStatusBus,
) : ViewModel() {

    private val started = MutableStateFlow(false)
    fun markStarted() { started.value = true }

    val show: StateFlow<Boolean?> = combine(prefs.flow.markStartup("prefs"), provider.observeProviders().markStartup("providers"), started) { p, ps, st ->
        shouldShowOnboarding(p.hasSeenOnboarding, ps.size, st)
    }.markStartup("onboarding.show")
        .catchWithFallback("onboarding.show", false)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val summary: StateFlow<SourceSummary?> = provider.observeProviders().flatMapLatest { ps ->
        val p = ps.lastOrNull() ?: return@flatMapLatest flowOf(null)
        combine(channelDao.observeCount(p.id), movieDao.observeCount(p.id), seriesDao.observeCount(p.id)) { c, m, s ->
            SourceSummary(p.name, p.kind, c, m, s)
        }.atMostEvery(500)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val syncStatus = bus.status
    val failure = bus.failure

    fun dismiss() { viewModelScope.launch { prefs.markOnboardingSeen() } }

    fun loginWithCredentials(
        username: String,
        password: String,
        onBusy: (Boolean) -> Unit,
        onError: (String) -> Unit,
    ) {
        val u = username.trim()
        if (u.isEmpty() || password.isEmpty()) {
            onError("يرجى إدخال اسم المستخدم وكلمة المرور")
            return
        }
        viewModelScope.launch {
            onBusy(true)
            runCatching {
                val cfg = AkkrahRemoteConfig.fetch()
                val host = cfg.serverUrl
                require(host.isNotBlank()) { "خدمة البث قيد التهيئة حالياً" }
                val id = provider.addXtream("عكره TV", host, u, password)
                sync.request(id, force = true)
                prefs.markOnboardingSeen()
            }.onFailure { err ->
                val raw = err.message.orEmpty().lowercase()
                val friendly = when {
                    "401" in raw || "403" in raw || "auth" in raw -> "اسم المستخدم أو كلمة المرور غير صحيحة"
                    "expired" in raw -> "انتهت صلاحية اشتراكك، يرجى التجديد من متجر عكره"
                    else -> "تعذر الاتصال بالخدمة حالياً، تحقق من البيانات وحاول مرة أخرى"
                }
                onError(friendly)
            }
            onBusy(false)
        }
    }
}

@Composable
fun OnboardingWizard(
    onOpenSettings: () -> Unit,
    vm: OnboardingViewModel = hiltViewModel(),
) {
    LaunchedEffect(Unit) { vm.markStarted() }

    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val userFocus = remember { FocusRequester() }
    val passFocus = remember { FocusRequester() }
    val touch = com.ultratv.tv.nativeapp.ui.mobile.LocalTouch.current

    LaunchedEffect(Unit) {
        runCatching { userFocus.requestFocus() }
    }

    val submit = {
        errorMsg = null
        vm.loginWithCredentials(
            username = username,
            password = password,
            onBusy = { busy = it },
            onError = { errorMsg = it },
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0x55004AAD), Color(0xFF060B16), Color(0xFF03060D)),
                ),
            )
            .then(if (touch) Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(20.dp) else Modifier.padding(48.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xEB0D1628))
                .border(1.dp, Color(0x3838BDF8), RoundedCornerShape(20.dp))
                .padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LogoMark(sizePx = 88)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "عكره TV",
                fontFamily = Sora,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 28.sp,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "سجل دخولك بحسابك للاستمتاع بالمشاهدة",
                fontSize = 15.sp,
                color = Color(0xFFB8C7E0),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(24.dp))

            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF071021),
                unfocusedContainerColor = Color(0xFF071021),
                focusedBorderColor = Color(0xFF38BDF8),
                unfocusedBorderColor = Color(0xFF1B2D52),
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedLabelColor = Color(0xFF38BDF8),
                unfocusedLabelColor = Color(0xFF8FA3C4),
                cursorColor = Color(0xFF38BDF8),
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("اسم المستخدم", color = Color(0xFFB8C7E0)) },
                singleLine = true,
                enabled = !busy,
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { runCatching { passFocus.requestFocus() } }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(userFocus),
            )

            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("كلمة المرور", color = Color(0xFFB8C7E0)) },
                singleLine = true,
                enabled = !busy,
                visualTransformation = PasswordVisualTransformation(),
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (!busy) submit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(passFocus),
            )

            if (errorMsg != null) {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x26EF4444))
                        .border(1.dp, Color(0x73EF4444), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = errorMsg!!,
                        color = Color(0xFFFCA5A5),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            FocusSurface(
                onClick = { if (!busy) submit() },
                shape = RoundedCornerShape(12.dp),
                bg = Ux.Accent,
                focusedBg = Color(0xFF1E6BFF),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
            ) { _ ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (busy) "جاري تسجيل الدخول..." else "تسجيل الدخول",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "ليس لديك اشتراك؟ اطلب اشتراكك الآن من متجر عكره",
                    color = Color(0xFF8FA3C4),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
