package pe.rutausegura.app.data

enum class Lighting(val label: String) { BUENA("Buena"), REGULAR("Regular"), MALA("Mala") }
enum class RiskLevel(val label: String) { BAJO("Riesgo bajo"), MEDIO("Riesgo medio"), ALTO("Riesgo alto") }

/** dayIndex: 0 = lunes ... 6 = domingo */
data class RiskInput(val hour: Int, val dayIndex: Int, val lighting: Lighting, val recentReports: Int)

data class RiskResult(
    val level: RiskLevel,
    val reasons: List<String>,
    val extraMinutes: Int,
    val advice: String
)

/** Puerto del modelo: permite cambiar el árbol por otro modelo sin tocar la interfaz. */
interface RiskModel {
    fun predict(input: RiskInput): RiskResult
}

/**
 * Árbol de decisión (clasificación supervisada) que estima el riesgo de una ruta
 * según hora, día, iluminación y reportes recientes de la zona.
 * Reglas de la prueba de concepto; se pueden reemplazar por las exportadas del modelo en Python.
 */
object DecisionTreeRiskModel : RiskModel {
    override fun predict(input: RiskInput): RiskResult {
        val noche = input.hour >= 21 || input.hour < 5
        val atardecer = input.hour in 18..20
        val findeNoche = noche && input.dayIndex in 4..5 // viernes y sábado
        val r = input.recentReports

        val reasons = mutableListOf<String>()
        reasons += when {
            noche -> "Horario nocturno (%02d:00)".format(input.hour)
            atardecer -> "Atardecer: baja la luz natural (%02d:00)".format(input.hour)
            else -> "Horario diurno (%02d:00)".format(input.hour)
        }
        if (findeNoche) reasons += "Viernes o sábado por la noche: más movimiento nocturno"
        reasons += "Iluminación ${input.lighting.label.lowercase()}"
        reasons += "$r reportes en las últimas 24 horas"

        val level = when {
            r >= 5 -> RiskLevel.ALTO
            input.lighting == Lighting.MALA ->
                if (noche || r >= 2) RiskLevel.ALTO else RiskLevel.MEDIO
            input.lighting == Lighting.REGULAR ->
                if (noche) { if (r >= 2) RiskLevel.ALTO else RiskLevel.MEDIO }
                else { if (r >= 3) RiskLevel.MEDIO else RiskLevel.BAJO }
            else ->
                if (noche && (r >= 3 || findeNoche)) RiskLevel.MEDIO
                else if (r >= 4) RiskLevel.MEDIO
                else RiskLevel.BAJO
        }

        return when (level) {
            RiskLevel.BAJO -> RiskResult(level, reasons, 0,
                "Puedes seguir tu ruta habitual. Si quieres ir más tranquilo, activa el viaje acompañado.")
            RiskLevel.MEDIO -> RiskResult(level, reasons, 4,
                "Prefiere calles iluminadas y transitadas, evita detenerte en la zona y activa el viaje acompañado.")
            RiskLevel.ALTO -> RiskResult(level, reasons, 8,
                "Te recomendamos una ruta alternativa por vías iluminadas, aunque sea un poco más larga, y activar el viaje acompañado antes de salir.")
        }
    }
}
