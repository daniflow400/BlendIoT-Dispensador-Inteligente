package com.ejemplo.dispensador

object Protocolo {
    val bebidas = listOf("Naranja + Pepino", "Naranja + Mango", "Pepino + Mango")
    const val MAX_TELEMETRIA_MS = 8000L
    fun orden(comando: String, bebida: Int, fecha: Long): Map<String, Any> {
        require(comando in listOf("SELECT", "START", "STOP"))
        require(if (comando == "STOP") bebida == 0 else bebida in 1..3)
        require(fecha in 1704067200000L until 4102444800000L)
        val id = fecha.toString()
        return mapOf("comando" to comando, "bebida" to bebida,
            "idComando" to id, "fechaComando" to id, "ejecutar" to true)
    }
    fun fresca(ahora: Long, ultima: Long): Boolean =
        ultima > 0 && ahora - ultima in -2000L..MAX_TELEMETRIA_MS

    fun fase(nombre: String): String = when (nombre) {
        "MENU" -> "Disponible"
        "VERIFICANDO" -> "Verificando vaso"
        "PREPARANDO" -> "Preparando mezcla"
        "MEZCLANDO" -> "Mezclando sabores"
        "SIRVIENDO" -> "Sirviendo bebida"
        "FINALIZADO" -> "Bebida lista"
        "CANCELADO" -> "Cancelado · vacía y confirma en el equipo"
        else -> "Sin conexión"
    }

    fun resultado(codigo: String): String = when (codigo) {
        "ACEPTADO" -> "Orden aceptada por Arduino"
        "SIN_VASO" -> "Coloca el vaso antes de preparar"
        "OCUPADO" -> "El dispensador está ocupado"
        "SIN_PROCESO" -> "No hay preparación en curso"
        "BLOQUEADO" -> "Vacía el mezclador y confirma localmente"
        "DESHABILITADO" -> "Control remoto deshabilitado por el administrador"
        "VENCIDO" -> "Orden caducada. Genera una nueva"
        "REPETIDO" -> "Orden ya procesada"
        "SIN_ENLACE" -> "Sin enlace con Arduino"
        "SIN_ACK" -> "Arduino no confirmó; verifica el equipo antes de repetir"
        "SIN_RELOJ" -> "ESP32 sin reloj sincronizado"
        "ERROR_MEMORIA" -> "Error de memoria de ESP32; revisa el equipo"
        "INVALIDO" -> "Orden rechazada por formato"
        else -> codigo
    }
}
