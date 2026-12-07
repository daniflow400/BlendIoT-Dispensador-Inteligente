package com.ejemplo.dispensador.historial;

import android.content.Context;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

@Database(entities = {OrdenLocal.class}, version = 1, exportSchema = true)
public abstract class HistorialDatabase extends RoomDatabase {
    public abstract OrdenDao ordenes();
    private static volatile HistorialDatabase instancia;

    public static HistorialDatabase obtener(Context context) {
        if (instancia == null) {
            synchronized (HistorialDatabase.class) {
                if (instancia == null) {
                    instancia = Room.databaseBuilder(context.getApplicationContext(),
                        HistorialDatabase.class, "blendiot_historial.db").build();
                }
            }
        }
        return instancia;
    }
}
