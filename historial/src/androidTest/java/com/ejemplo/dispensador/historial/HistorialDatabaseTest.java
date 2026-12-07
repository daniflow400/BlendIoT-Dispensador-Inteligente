package com.ejemplo.dispensador.historial;

import androidx.room.Room;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class HistorialDatabaseTest {
    @Test public void conservaOrdenesSinDuplicarYAislaUsuarios() {
        HistorialDatabase db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().getTargetContext(),
            HistorialDatabase.class).allowMainThreadQueries().build();
        try {
            OrdenDao dao = db.ordenes();
            OrdenLocal uno = new OrdenLocal("a","1",100,"SELECT","ACEPTADO","");
            dao.insertar(uno);
            dao.insertar(uno);
            dao.insertar(new OrdenLocal("a","2",200,"START","ACEPTADO",""));
            dao.insertar(new OrdenLocal("b","1",300,"STOP","ACEPTADO",""));
            assertEquals(2, dao.consultar("a").size());
            assertEquals("2", dao.consultar("a").get(0).id);
            assertEquals(1, dao.consultar("b").size());
            assertTrue(dao.consultar("c").isEmpty());
        } finally {
            db.close();
        }
    }
}
