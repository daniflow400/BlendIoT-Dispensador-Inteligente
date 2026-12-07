package com.ejemplo.dispensador.historial;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import java.util.List;

@Dao
public interface OrdenDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertar(OrdenLocal orden);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertarAnteriores(List<OrdenLocal> ordenes);

    @Query("SELECT * FROM ordenes WHERE uid = :uid ORDER BY fecha DESC, id DESC LIMIT 100")
    List<OrdenLocal> consultar(String uid);
}
