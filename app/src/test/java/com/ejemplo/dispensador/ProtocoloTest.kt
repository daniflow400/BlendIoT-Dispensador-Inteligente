package com.ejemplo.dispensador

import org.junit.Assert.*
import org.junit.Test

class ProtocoloTest {
    private val fecha = 1796620000123L

    @Test fun comandoCompatibleConV3() {
        val orden = Protocolo.orden("SELECT", 2, fecha)
        assertEquals("1796620000123", orden["idComando"])
        assertEquals(orden["idComando"], orden["fechaComando"])
        assertEquals(2, orden["bebida"])
        assertEquals(true, orden["ejecutar"])
        assertEquals("SELECT", orden["comando"])
    }

    @Test fun detenerUsaCero() {
        assertEquals(0, Protocolo.orden("STOP", 0, fecha)["bebida"])
    }

    @Test(expected = IllegalArgumentException::class)
    fun noHayCuartaBebida() { Protocolo.orden("START", 4, fecha) }

    @Test(expected = IllegalArgumentException::class)
    fun noDetenerConBebida() { Protocolo.orden("STOP", 1, fecha) }

    @Test(expected = IllegalArgumentException::class)
    fun relojInvalido() { Protocolo.orden("START", 1, 0L) }

    @Test fun telemetriaVigente() {
        assertTrue(Protocolo.fresca(fecha, fecha - 1000))
        assertFalse(Protocolo.fresca(fecha, fecha - 9000))
        assertFalse(Protocolo.fresca(fecha, 0))
        assertFalse(Protocolo.fresca(fecha, fecha + 3000))
    }
}
