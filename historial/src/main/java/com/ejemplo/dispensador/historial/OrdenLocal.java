package com.ejemplo.dispensador.historial;

import androidx.annotation.NonNull;
import androidx.room.Entity;

@Entity(tableName = "ordenes", primaryKeys = {"uid", "id"})
public class OrdenLocal {
    @NonNull public final String uid;
    @NonNull public final String id;
    public final long fecha;
    @NonNull public final String descripcion;
    @NonNull public final String resultado;
    @NonNull public final String textoAnterior;

    public OrdenLocal(@NonNull String uid, @NonNull String id, long fecha,
                      @NonNull String descripcion, @NonNull String resultado,
                      @NonNull String textoAnterior) {
        this.uid = uid;
        this.id = id;
        this.fecha = fecha;
        this.descripcion = descripcion;
        this.resultado = resultado;
        this.textoAnterior = textoAnterior;
    }
}
