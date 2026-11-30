package cz.remeslnikzarohem.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import cz.remeslnikzarohem.app.network.*
import cz.remeslnikzarohem.app.sync.AppUpdater
import cz.remeslnikzarohem.app.sync.PortalSyncWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private val BrandGreen = Color(0xFF16A34A)
private val BrandDarkGreen = Color(0xFF15803D)
private val BrandBg = Color(0xFFF8FAFC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Schedule automatic background sync every 15 minutes
        val syncWork = PeriodicWorkRequestBuilder<PortalSyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(applicationContext).enqueueUniquePeriodicWork(
            "rzr_portal_sync",
            ExistingPeriodicWorkPolicy.UPDATE,
            syncWork
        )

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = BrandGreen,
                    secondary = BrandDarkGreen,
                    background = BrandBg
                )
            ) {
                PortalNativeApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortalNativeApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { PortalApi.create() }
    val prefs = remember { context.getSharedPreferences("rzr_auth", Context.MODE_PRIVATE) }

    var token by remember { mutableStateOf(prefs.getString("bearer_token", null)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var categories by remember { mutableStateOf<List<CategoryDto>>(emptyList()) }
    var towns by remember { mutableStateOf<List<TownDto>>(emptyList()) }
    var requests by remember { mutableStateOf<List<RequestItemDto>>(emptyList()) }
    var tradespeople by remember { mutableStateOf<List<TradespersonDto>>(emptyList()) }
    var selectedRequest by remember { mutableStateOf<RequestItemDto?>(null) }
    var appVersionInfo by remember { mutableStateOf<AppVersionResponse?>(null) }
    var lastSyncLabel by remember { mutableStateOf("Synchronizuji...") }
    var me by remember { mutableStateOf<MeDto?>(null) }

    suspend fun syncAll() {
        try {
            val authHeader = token?.let { "Bearer $it" }
            val boot = api.getBootstrap(authHeader)
            categories = boot.categories
            towns = boot.towns
            me = boot.me
            requests = api.getRequests().requests
            tradespeople = api.getTradespeople().tradespeople
            appVersionInfo = api.getAppVersion()
            lastSyncLabel = "Synchronizováno živě (${requests.size} poptávek)"
        } catch (e: Exception) {
            lastSyncLabel = "Offline / chyba spojení"
        }
    }

    // Immediate sync + automatic live polling every 25s while app is open
    LaunchedEffect(token) {
        while (true) {
            syncAll()
            delay(25_000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = BrandGreen,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = {
                    Column {
                        Text("Řemeslník za rohem", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text(lastSyncLabel, fontSize = 11.sp, color = Color(0xFFDCFCE7))
                    }
                },
                actions = {
                    IconButton(onClick = { scope.launch { syncAll() } }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Synchronizovat nyní")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                NavigationBarItem(
                    selected = activeTab == 0,
                    onClick = { selectedRequest = null; activeTab = 0 },
                    icon = { Icon(Icons.Default.List, null) },
                    label = { Text("Poptávky") }
                )
                NavigationBarItem(
                    selected = activeTab == 1,
                    onClick = { selectedRequest = null; activeTab = 1 },
                    icon = { Icon(Icons.Default.AddCircle, null) },
                    label = { Text("Zadat") }
                )
                NavigationBarItem(
                    selected = activeTab == 2,
                    onClick = { selectedRequest = null; activeTab = 2 },
                    icon = { Icon(Icons.Default.Build, null) },
                    label = { Text("Řemeslníci") }
                )
                NavigationBarItem(
                    selected = activeTab == 3,
                    onClick = { selectedRequest = null; activeTab = 3 },
                    icon = { Icon(Icons.Default.Person, null) },
                    label = { Text("Účet") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BrandBg)
                .padding(padding)
        ) {
            if (selectedRequest != null) {
                RequestDetailNativeScreen(
                    requestId = selectedRequest!!.id,
                    token = token,
                    api = api,
                    onBack = {
                        selectedRequest = null
                        scope.launch { syncAll() }
                    }
                )
            } else {
                when (activeTab) {
                    0 -> RequestsListNativeScreen(requests) { item -> selectedRequest = item }
                    1 -> CreateRequestNativeScreen(categories, towns, api) {
                        scope.launch { syncAll() }
                        activeTab = 0
                    }
                    2 -> TradespeopleNativeScreen(tradespeople)
                    3 -> AccountAndUpdateNativeScreen(
                        me = me,
                        token = token,
                        appVersion = appVersionInfo,
                        api = api,
                        onLoggedIn = { newTok ->
                            prefs.edit().putString("bearer_token", newTok).apply()
                            token = newTok
                        },
                        onLogout = {
                            prefs.edit().remove("bearer_token").apply()
                            token = null
                            me = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun RequestsListNativeScreen(items: List<RequestItemDto>, onSelect: (RequestItemDto) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items) { req ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(req) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            req.category_name_snapshot,
                            color = BrandDarkGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(req.town_name_snapshot, color = Color.Gray, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(req.title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(req.description, maxLines = 2, fontSize = 13.sp, color = Color(0xFF475569))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Reakce: ${req.offers_count}/${req.max_offers} • ${req.desired_timeline}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandGreen
                    )
                }
            }
        }
    }
}

@Composable
fun RequestDetailNativeScreen(
    requestId: Int,
    token: String?,
    api: PortalApi,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<RequestItemDto?>(null) }
    var offerMsg by remember { mutableStateOf("") }
    var offerPrice by remember { mutableStateOf("") }
    var offerTimeline by remember { mutableStateOf("Do 14 dnů") }
    var feedback by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(requestId, token) {
        try {
            detail = api.getRequestDetail(requestId, token?.let { "Bearer $it" })
        } catch (_: Exception) {
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Zpět na poptávky") }
        detail?.let { d ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "${d.category_name_snapshot} • ${d.town_name_snapshot}",
                        color = BrandDarkGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(d.title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(d.description, fontSize = 14.sp, color = Color(0xFF334155))
                    Spacer(Modifier.height(12.dp))
                    if (d.can_see_contact == true && d.customer_contact != null) {
                        Surface(color = Color(0xFFF0FDF4), shape = RoundedCornerShape(12.dp)) {
                            Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
                                Text("Kontakt na zákazníka", fontWeight = FontWeight.Bold, color = BrandDarkGreen)
                                Text("${d.customer_contact.name} • ${d.customer_contact.phone}")
                                Text(d.customer_contact.email, fontSize = 13.sp)
                            }
                        }
                    } else {
                        Text(
                            "Kontakt vidí pouze přihlášený schválený řemeslník v oboru.",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                }
            }

            if (token != null && d.status != "locked") {
                Spacer(Modifier.height(16.dp))
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Poslat reakci zákazníkovi", fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = offerMsg,
                            onValueChange = { offerMsg = it },
                            label = { Text("Zpráva *") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = offerPrice,
                            onValueChange = { offerPrice = it },
                            label = { Text("Orientační cena (Kč)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = offerTimeline,
                            onValueChange = { offerTimeline = it },
                            label = { Text("Termín realizace *") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        feedback?.let { Text(it, color = BrandDarkGreen, fontWeight = FontWeight.Bold) }
                        Button(
                            onClick = {
                                scope.launch {
                                    try {
                                        val res = api.sendOffer(
                                            d.id,
                                            "Bearer $token",
                                            OfferPayload(offerMsg, offerPrice.toDoubleOrNull() ?: 0.0, offerTimeline)
                                        )
                                        feedback = res.message ?: res.error ?: "Odesláno"
                                    } catch (e: Exception) {
                                        feedback = "Chyba odeslání reakce."
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Odeslat reakci")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateRequestNativeScreen(
    categories: List<CategoryDto>,
    towns: List<TownDto>,
    api: PortalApi,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Zadat poptávku ZDARMA", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Co potřebujete? *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Popis práce *") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Vaše jméno *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("E-mail *") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Telefon *") }, modifier = Modifier.fillMaxWidth())
        status?.let { Text(it, color = BrandDarkGreen, fontWeight = FontWeight.Bold) }
        Button(
            onClick = {
                scope.launch {
                    try {
                        val res = api.createRequest(
                            CreateRequestPayload(
                                title = title,
                                description = desc.ifBlank { title },
                                category_id = categories.firstOrNull()?.id ?: 1,
                                town_id = towns.firstOrNull()?.id ?: 1,
                                desired_timeline = "Do 14 dnů",
                                customer_name = name,
                                customer_email = email,
                                customer_phone = phone
                            )
                        )
                        status = res.message ?: res.error
                        if (res.ok) onDone()
                    } catch (_: Exception) {
                        status = "Nepodařilo se odeslat poptávku."
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Odeslat poptávku ZDARMA")
        }
    }
}

@Composable
fun TradespeopleNativeScreen(items: List<TradespersonDto>) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items) { tp ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(tp.company_name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                    Text(
                        "IČO: ${tp.ico} ${if (tp.ares_verified) "• ARES ✓" else ""} • ${tp.tariff}",
                        fontSize = 12.sp,
                        color = BrandDarkGreen
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(tp.categories.joinToString(" • "), fontSize = 13.sp, color = Color(0xFF475569))
                    Spacer(Modifier.height(6.dp))
                    Text("★ ${tp.avg_rating} (${tp.review_count} recenzí) • Dostupnost: ${tp.availability}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AccountAndUpdateNativeScreen(
    me: MeDto?,
    token: String?,
    appVersion: AppVersionResponse?,
    api: PortalApi,
    onLoggedIn: (String) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var updateMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (me != null && token != null) {
                    Text("Přihlášen: ${me.full_name}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    Text(me.email, color = Color.Gray)
                    Button(onClick = onLogout, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))) {
                        Text("Odhlásit se")
                    }
                } else {
                    Text("Přihlášení řemeslníka", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("E-mail") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Heslo") },
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    msg?.let { Text(it, color = Color(0xFFDC2626)) }
                    Button(
                        onClick = {
                            scope.launch {
                                try {
                                    val r = api.login(LoginRequest(email, password))
                                    if (r.ok && r.token != null) onLoggedIn(r.token)
                                    else msg = r.error ?: "Chyba přihlášení"
                                } catch (_: Exception) {
                                    msg = "Chyba spojení"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Přihlásit se")
                    }
                }
            }
        }

        // Direct OTA APK Self-Updater from Website
        Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Aktualizace aplikace (přímo z našeho webu)", fontWeight = FontWeight.ExtraBold)
                Text("Nainstalovaná verze: ${BuildConfig.VERSION_NAME} (kód ${BuildConfig.VERSION_CODE})", fontSize = 13.sp)
                Text("Poslední verze na portálu: ${appVersion?.version ?: "1.0.0"} (kód ${appVersion?.apk_version_code ?: 1})", fontSize = 13.sp, color = BrandDarkGreen)
                updateMsg?.let { Text(it, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                Button(
                    onClick = {
                        val url = appVersion?.apk_download_url
                        if (url.isNullOrBlank()) {
                            updateMsg = "Používáte nejnovější verzi aplikace."
                        } else {
                            scope.launch {
                                updateMsg = "Stahuji aktualizaci APK..."
                                val res = AppUpdater.downloadAndInstallApk(context, url)
                                updateMsg = if (res.isSuccess) "Instalační balíček připraven." else "Chyba stahování aktualizace."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Zkontrolovat a stáhnout aktualizaci APK")
                }
            }
        }
    }
}
