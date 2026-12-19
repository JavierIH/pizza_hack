package dev.javierih.pizzahack

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.javierih.pizzahack.data.Chain
import dev.javierih.pizzahack.data.Deal
import dev.javierih.pizzahack.data.DealRepository
import dev.javierih.pizzahack.data.Location
import dev.javierih.pizzahack.data.Site
import dev.javierih.pizzahack.data.Updater
import dev.javierih.pizzahack.data.visible
import dev.javierih.pizzahack.ui.Actions
import dev.javierih.pizzahack.ui.MainScreen
import dev.javierih.pizzahack.ui.PizzaTheme
import dev.javierih.pizzahack.ui.UiState
import dev.javierih.pizzahack.work.ScanWorker
import dev.javierih.pizzahack.work.UpdateInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PizzaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ScanWorker.ensureChannel(this)
        UpdateInstaller.ensureChannel(this)
        ScanWorker.schedule(this)
    }
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = DealRepository(app)
    private var all: List<Deal> = repo.cachedDeals()
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state

    init {
        _state.value = UiState(
            onlyMedium = repo.onlyMedium,
            hideOtherZones = repo.hideOtherZones,
            onlyCodes = repo.onlyCodes,
            onlyDelivery = repo.onlyDelivery,
            onlyPriced = repo.onlyPriced,
            sites = repo.enabledSites(),
            location = repo.location,
            lastScan = repo.lastScan(),
            log = repo.lastLog(),
        )
        recompute()
        if (System.currentTimeMillis() - repo.lastScan() > 30 * 60_000L) scan()
        checkUpdate()
    }

    // ------------------------------------------------------------------ self-update

    private var updateJob: Job? = null

    /** Looks for a newer GitHub release; [then] runs if one is found. */
    fun checkUpdate(then: (() -> Unit)? = null) {
        viewModelScope.launch {
            val r = runCatching { Updater.check(BuildConfig.VERSION_NAME) }.getOrNull() ?: return@launch
            _state.update { it.copy(update = r) }
            then?.invoke()
        }
    }

    /** Downloads the new APK and hands it to the system installer. */
    fun downloadAndInstall() {
        val r = _state.value.update ?: return
        if (updateJob?.isActive == true) return
        updateJob = viewModelScope.launch {
            _state.update { it.copy(updateStatus = "DESCARGANDO 0%") }
            runCatching {
                var last = -1
                val apk = Updater.download(getApplication(), r) { f ->
                    val pct = (f * 100).toInt()
                    if (pct != last) { last = pct; _state.update { it.copy(updateStatus = "DESCARGANDO $pct%") } }
                }
                _state.update { it.copy(updateStatus = "INSTALANDO…") }
                withContext(Dispatchers.IO) { UpdateInstaller.install(getApplication(), apk) }
            }.onFailure { e -> _state.update { it.copy(updateStatus = "ERROR: ${e.message ?: e.javaClass.simpleName}") } }
        }
    }

    private var rescanQueued = false

    fun scan() {
        if (_state.value.scanning) { rescanQueued = true; return }
        _state.update { it.copy(scanning = true) }
        viewModelScope.launch {
            runCatching { repo.scan() }
                .onSuccess { r -> all = r.deals; _state.update { it.copy(lastScan = r.at, log = r.log) } }
                .onFailure { e -> _state.update { it.copy(log = listOf("FATAL: ${e.message}")) } }
            _state.update { it.copy(scanning = false) }
            recompute()
            if (rescanQueued) { rescanQueued = false; scan() }
        }
    }

    /** Zones are classified while parsing, so a new location needs a fresh scan. */
    fun setLocation(loc: Location) {
        if (loc.city.isBlank() || loc == repo.location) return
        repo.location = loc
        _state.update { it.copy(location = repo.location) }
        scan()
    }

    fun selectChain(c: Chain?) { _state.update { it.copy(chain = c) }; recompute() }
    fun toggleMedium() { repo.onlyMedium = !repo.onlyMedium; _state.update { it.copy(onlyMedium = repo.onlyMedium) }; recompute() }
    fun toggleZones() { repo.hideOtherZones = !repo.hideOtherZones; _state.update { it.copy(hideOtherZones = repo.hideOtherZones) }; recompute() }
    fun toggleDelivery() { repo.onlyDelivery = !repo.onlyDelivery; _state.update { it.copy(onlyDelivery = repo.onlyDelivery) }; recompute() }
    fun togglePriced() { repo.onlyPriced = !repo.onlyPriced; _state.update { it.copy(onlyPriced = repo.onlyPriced) }; recompute() }
    fun toggleCodes() { repo.onlyCodes = !repo.onlyCodes; _state.update { it.copy(onlyCodes = repo.onlyCodes) }; recompute() }
    fun toggleUsed(id: String) { repo.toggleUsed(id); recompute() }
    fun toggleSite(site: Site) {
        repo.toggleSite(site)
        _state.update { it.copy(sites = repo.enabledSites()) }
        // Hide results from a disabled site right away; re-enabling needs a new scan.
        all = all.filter { it.source.site in repo.enabledSites() }
        recompute()
    }

    private fun recompute() {
        val s = _state.value
        val used = repo.usedIds()
        val list = all.visible(s.onlyMedium, s.hideOtherZones, s.onlyCodes, s.chain, s.onlyDelivery, s.onlyPriced)
            .sortedBy { if (it.id in used) 1 else 0 } // used ones sink to the bottom
        _state.update { it.copy(deals = list, totalCount = all.size, usedIds = used) }
    }
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    // Returning from "install unknown apps" settings: continue the update if it was allowed.
    private val installPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (packageManager.canRequestPackageInstalls()) vm.downloadAndInstall()
        else Toast.makeText(this, "> SIN PERMISO PARA INSTALAR", Toast.LENGTH_SHORT).show()
    }

    private fun startUpdate() {
        if (packageManager.canRequestPackageInstalls()) return vm.downloadAndInstall()
        Toast.makeText(this, "Permite instalar apps de PIZZA//HACK para actualizar", Toast.LENGTH_LONG).show()
        installPermission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
    }

    /** Opened from the "new version" notification: update right away. */
    private fun handleUpdateIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(UpdateInstaller.EXTRA_UPDATE, false) != true) return
        intent.removeExtra(UpdateInstaller.EXTRA_UPDATE)
        if (vm.state.value.update != null) startUpdate() else vm.checkUpdate { startUpdate() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUpdateIntent(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)

        val actions = object : Actions {
            override fun scan() = vm.scan()
            override fun selectChain(c: Chain?) = vm.selectChain(c)
            override fun toggleMedium() = vm.toggleMedium()
            override fun toggleZones() = vm.toggleZones()
            override fun toggleCodes() = vm.toggleCodes()
            override fun toggleDelivery() = vm.toggleDelivery()
            override fun toggleUsed(id: String) = vm.toggleUsed(id)
            override fun toggleSite(site: Site) = vm.toggleSite(site)
            override fun setLocation(loc: Location) = vm.setLocation(loc)
            override fun update() = startUpdate()
            override fun togglePriced() = vm.togglePriced()
            override fun copy(code: String) {
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", code))
                Toast.makeText(this@MainActivity, "> $code COPIADO", Toast.LENGTH_SHORT).show()
            }
            override fun open(url: String) = view(Uri.parse(url))
            override fun findStore(c: Chain) = vm.state.value.location.let { loc ->
                view(Uri.parse("geo:0,0?q=" + Uri.encode("${c.label} ${loc.postalCode} ${loc.city}".replace(Regex("\\s+"), " "))))
            }
        }

        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            PizzaTheme { MainScreen(state, actions) }
        }
        if (savedInstanceState == null) handleUpdateIntent(intent)
    }

    private fun view(uri: Uri) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
            .onFailure { Toast.makeText(this, "No hay app para abrir esto", Toast.LENGTH_SHORT).show() }
    }
}
