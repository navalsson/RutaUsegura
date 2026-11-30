package pe.rutausegura.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pe.rutausegura.app.data.Lighting
import pe.rutausegura.app.data.RiskLevel

@Composable
fun RiskScreen(vm: AppViewModel) {
    when (vm.riskStep) {
        1 -> RiskInputStep(vm)
        2 -> RiskProcessingStep()
        3 -> RiskResultStep(vm)
        else -> RiskAdviceStep(vm)
    }
}

@Composable
private fun Label(text: String) =
    Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Azul, modifier = Modifier.padding(top = 4.dp))

@Composable
private fun OptionRow(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) Azul else Color.White)
            .border(1.dp, Color(0xFFCCD3E0), shape)
            .clickable(onClick = onClick).padding(14.dp)
    ) {
        Text(text, fontSize = 16.sp, color = if (selected) Color.White else Color(0xFF333333),
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, t ->
            Box(
                Modifier.weight(1f).clip(shape)
                    .background(if (i == selected) Azul else Color.White)
                    .border(1.dp, Color(0xFFCCD3E0), shape)
                    .clickable { onSelect(i) }.padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(t, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = if (i == selected) Color.White else Color(0xFF333333))
            }
        }
    }
}

@Composable
private fun RoundBtn(text: String, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(Azul).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
}

private fun levelColor(l: RiskLevel) = when (l) {
    RiskLevel.BAJO -> Verde
    RiskLevel.MEDIO -> Naranja
    RiskLevel.ALTO -> Rojo
}

// ---- Paso 1: ingreso de datos ----
@Composable
private fun RiskInputStep(vm: AppViewModel) {
    var showReport by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header("Ruta segura con IA", "Paso 1 de 3 · Datos del recorrido")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Label("¿Por qué zona vas a pasar?")
            vm.zonas.forEach { z -> OptionRow(z, z == vm.riskZone) { vm.changeRiskZone(z) } }
            Label("Hora de salida")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                RoundBtn("−") { vm.changeRiskHour(vm.riskHour - 1) }
                Text("%02d:00".format(vm.riskHour), fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Azul)
                RoundBtn("+") { vm.changeRiskHour(vm.riskHour + 1) }
            }
            Label("Día")
            ChipRow(listOf("L", "M", "X", "J", "V", "S", "D"), vm.riskDay) { vm.changeRiskDay(it) }
            Label("Iluminación de la zona")
            ChipRow(Lighting.values().map { it.label }, vm.riskLight.ordinal) { vm.changeRiskLight(Lighting.values()[it]) }
            Text(
                "Reportes de la comunidad en las últimas 24 h: ${vm.riskReports?.toString() ?: "consultando…"}",
                fontSize = 15.sp, color = Color(0xFF444444), modifier = Modifier.padding(top = 4.dp)
            )
            MessageBox(vm.message, vm.messageOk)
            BigButton("Analizar ruta", onClick = { vm.analyzeRoute() })
            BigButton("Reportar un incidente en esta zona", onClick = { showReport = true }, color = Rojo, outlined = true)
            BigButton("Volver", onClick = { vm.riskBack() }, outlined = true)
        }
    }
    if (showReport) {
        AlertDialog(
            onDismissRequest = { showReport = false },
            title = { Text("¿Qué quieres reportar?") },
            text = {
                Column {
                    listOf("Actividad delictiva", "Peligro percibido", "Actividad sospechosa").forEach { cat ->
                        TextButton(onClick = { showReport = false; vm.reportZone(cat) }) { Text(cat, fontSize = 16.sp) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showReport = false }) { Text("Cancelar") } }
        )
    }
}

// ---- Paso 2: procesamiento ----
@Composable
private fun RiskProcessingStep() {
    Column(Modifier.fillMaxSize()) {
        Header("Ruta segura con IA", "Paso 2 de 3 · Analizando")
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CircularProgressIndicator(color = Azul, modifier = Modifier.size(72.dp))
            Text(
                "Analizando hora, día, iluminación y reportes recientes…",
                fontSize = 18.sp, textAlign = TextAlign.Center, color = Azul,
                fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 24.dp)
            )
        }
    }
}

// ---- Paso 3: resultado de la predicción ----
@Composable
private fun RiskResultStep(vm: AppViewModel) {
    val res = vm.riskResult ?: return
    Column(Modifier.fillMaxSize()) {
        Header("Resultado", "Paso 3 de 3 · Predicción de riesgo")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(levelColor(res.level)).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(res.level.label, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${vm.riskZone} · %02d:00".format(vm.riskHour), color = Color.White, fontSize = 16.sp)
                }
            }
            Label("Factores considerados")
            res.reasons.forEach { Text("• $it", fontSize = 16.sp, color = Color(0xFF333333)) }
            Text(
                "Estimación referencial de un modelo de prueba (exactitud de 88,9 % en datos de prueba). No reemplaza tu criterio ni a las autoridades.",
                fontSize = 13.sp, color = Color(0xFF666666), modifier = Modifier.padding(top = 4.dp)
            )
            BigButton("Ver recomendación", onClick = { vm.showRecommendation() })
            BigButton("Cambiar datos", onClick = { vm.riskBack() }, outlined = true)
        }
    }
}

// ---- Paso 4: recomendación ----
@Composable
private fun RiskAdviceStep(vm: AppViewModel) {
    val res = vm.riskResult ?: return
    Column(Modifier.fillMaxSize()) {
        Header("Recomendación", "Cómo llegar más seguro")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(2.dp, levelColor(res.level), RoundedCornerShape(16.dp)).padding(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(res.level.label, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = levelColor(res.level))
                    Text(res.advice, fontSize = 17.sp, color = Color(0xFF333333))
                    if (res.extraMinutes > 0) {
                        Text("Tiempo adicional estimado de la ruta más segura: +${res.extraMinutes} min", fontSize = 15.sp, color = Color(0xFF555555))
                    }
                }
            }
            BigButton("Iniciar viaje acompañado", onClick = { vm.go(Screen.StartTrip) }, color = Verde)
            BigButton("Analizar otra ruta", onClick = { vm.openRisk() }, outlined = true)
            BigButton("Volver al inicio", onClick = { vm.go(Screen.StudentHome) }, outlined = true)
        }
    }
}
