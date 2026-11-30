package pe.rutausegura.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.util.Calendar
import pe.rutausegura.app.data.DecisionTreeRiskModel
import pe.rutausegura.app.data.Lighting
import pe.rutausegura.app.data.RiskInput
import pe.rutausegura.app.data.RiskResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import pe.rutausegura.app.data.AlertItem
import pe.rutausegura.app.data.LocationHelper
import pe.rutausegura.app.data.Profile
import pe.rutausegura.app.data.Repository
import pe.rutausegura.app.data.TripState

enum class Screen { Welcome, Login, Register, StudentHome, StartTrip, ActiveTrip, ContactLink, ContactDash, Risk }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)

    var profile by mutableStateOf(repo.savedProfile())
        private set
    var contactCode by mutableStateOf(repo.savedContactCode())
        private set
    var screen by mutableStateOf(
        when {
            repo.savedProfile() != null -> Screen.StudentHome
            repo.savedContactCode() != null -> Screen.ContactDash
            else -> Screen.Welcome
        }
    )
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var messageOk by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var plate by mutableStateOf("")
        private set
    var tripActive by mutableStateOf(false)
        private set
    var myLat by mutableStateOf<Double?>(null)
        private set
    var myLng by mutableStateOf<Double?>(null)
        private set

    private var tripJob: Job? = null

    fun go(s: Screen) { message = null; screen = s }
    fun show(msg: String?, ok: Boolean = false) { message = msg; messageOk = ok }

    fun back() {
        when (screen) {
            Screen.Register, Screen.ContactLink, Screen.Login -> go(Screen.Welcome)
            Screen.StartTrip -> go(Screen.StudentHome)
            Screen.Risk -> riskBack()
            else -> Unit
        }
    }

    // ---------- Registro (HU-01) ----------
    fun register(p: Profile) {
        viewModelScope.launch {
            busy = true
            repo.register(p)
                .onSuccess { profile = p; go(Screen.StudentHome) }
                .onFailure { show(it.message) }
            busy = false
        }
    }

    fun loginStudent(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (code.isBlank()) { show("Escribe tu código universitario."); return }
        viewModelScope.launch {
            busy = true
            repo.loginStudent(code)
                .onSuccess { profile = it; go(Screen.StudentHome) }
                .onFailure { show(it.message) }
            busy = false
        }
    }

    fun logout() {
        endTrip()
        repo.logout()
        profile = null
        contactCode = null
        go(Screen.Welcome)
    }

    // ---------- SOS (HU-02) ----------
    fun sendSos() {
        val p = profile ?: run { show("Primero debes registrarte."); return }
        if (busy) return
        viewModelScope.launch {
            busy = true
            val ctx = getApplication<Application>()
            val loc = if (LocationHelper.hasPermission(ctx)) {
                try { LocationHelper.current(ctx) } catch (e: Exception) { null }
            } else null
            if (loc == null) {
                show("No se pudo obtener la ubicación. Activa el permiso e intenta de nuevo.")
            } else {
                repo.sendAlert(p, loc.latitude, loc.longitude)
                    .onSuccess { show("Alerta enviada a ${p.contactName}. Código: $it", true) }
                    .onFailure { show(it.message) }
            }
            busy = false
        }
    }

    // ---------- Viaje acompañado (MVP 2) ----------
    fun startTrip(rawPlate: String) {
        val p = profile ?: return
        if (rawPlate.isBlank()) { show("Escribe la placa del vehículo."); return }
        plate = rawPlate.trim().uppercase()
        tripActive = true
        myLat = null; myLng = null
        go(Screen.ActiveTrip)
        tripJob?.cancel()
        tripJob = viewModelScope.launch {
            try {
                LocationHelper.updates(getApplication()).collect { loc ->
                    myLat = loc.latitude; myLng = loc.longitude
                    repo.updateTrip(p, plate, loc.latitude, loc.longitude, true)
                }
            } catch (e: Exception) {
                show("Se perdió la ubicación. Revisa el GPS.")
            }
        }
    }

    fun endTrip() {
        tripJob?.cancel()
        if (tripActive) profile?.let { repo.updateTrip(it, plate, myLat ?: 0.0, myLng ?: 0.0, false) }
        tripActive = false
        myLat = null; myLng = null
        if (screen == Screen.ActiveTrip) go(Screen.StudentHome)
    }

    // ---------- MVP 3: ruta segura con IA ----------
    val zonas = listOf("Zona universitaria", "Paradero principal", "Av. Balta", "Mercado Modelo", "Plaza de Armas")
    var riskStep by mutableStateOf(1)
        private set
    var riskZone by mutableStateOf(zonas[0])
        private set
    var riskHour by mutableStateOf(currentHour())
        private set
    var riskDay by mutableStateOf(currentDay())
        private set
    var riskLight by mutableStateOf(Lighting.REGULAR)
        private set
    var riskReports by mutableStateOf<Int?>(null)
        private set
    var riskResult by mutableStateOf<RiskResult?>(null)
        private set

    private fun currentHour() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    private fun currentDay() = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7

    fun openRisk() {
        riskStep = 1; riskResult = null; riskHour = currentHour(); riskDay = currentDay()
        go(Screen.Risk)
        loadReports()
    }
    fun changeRiskZone(z: String) { riskZone = z; loadReports() }
    fun changeRiskHour(h: Int) { riskHour = ((h % 24) + 24) % 24 }
    fun changeRiskDay(d: Int) { riskDay = d }
    fun changeRiskLight(l: Lighting) { riskLight = l }
    fun showRecommendation() { riskStep = 4 }

    fun riskBack() {
        when (riskStep) {
            1 -> go(Screen.StudentHome)
            3 -> riskStep = 1
            4 -> riskStep = 3
            else -> Unit
        }
    }

    private fun loadReports() {
        viewModelScope.launch {
            riskReports = null
            riskReports = repo.recentReports(riskZone)
        }
    }

    fun analyzeRoute() {
        viewModelScope.launch {
            show(null)
            riskStep = 2
            delay(1500)
            riskResult = DecisionTreeRiskModel.predict(RiskInput(riskHour, riskDay, riskLight, riskReports ?: 0))
            riskStep = 3
        }
    }

    fun reportZone(category: String) {
        val p = profile ?: return
        viewModelScope.launch {
            repo.sendReport(p, riskZone, category)
                .onSuccess { show("Reporte enviado. ¡Gracias por cuidar a la comunidad!", true); loadReports() }
                .onFailure { show(it.message) }
        }
    }

    // ---------- Contacto de confianza (HU-03) ----------
    fun linkContact(rawCode: String) {
        val code = rawCode.trim().uppercase()
        if (code.isBlank()) { show("Escribe el código universitario del estudiante."); return }
        viewModelScope.launch {
            busy = true
            repo.studentExists(code)
                .onSuccess { existe ->
                    if (existe) { repo.saveContactCode(code); contactCode = code; go(Screen.ContactDash) }
                    else show("No encontramos ese código universitario.")
                }
                .onFailure { show(it.message) }
            busy = false
        }
    }

    fun tripFlow(code: String): Flow<TripState?> = repo.tripFlow(code)
    fun alertsFlow(code: String): Flow<List<AlertItem>> = repo.alertsFlow(code)
    fun setAlertStatus(id: String, status: String) = repo.setAlertStatus(id, status)
}
