package com.ejemplo.dispensador.historial;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Acceso a Room fuera del hilo de interfaz; una cola mantiene el orden de escrituras y lecturas. */
public final class HistorialLocal {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private final Context app;

    public interface Resultado {
        void completar(List<OrdenLocal> filas, String error);
    }

    public HistorialLocal(Context context) {
        app = context.getApplicationContext();
    }

    private void migrarPreferencias(String uid, OrdenDao dao) {
        SharedPreferences prefs = app.getSharedPreferences("di_historial", Context.MODE_PRIVATE);
        String clave = "ordenes_" + uid;
        String anterior = prefs.getString(clave, "");
        if (anterior == null || anterior.trim().isEmpty()) return;
        List<OrdenLocal> filas = new ArrayList<>();
        String[] lineas = anterior.split("\\r?\\n");
        for (int i = 0; i < lineas.length; i++) {
            String texto = lineas[i].trim();
            if (texto.isEmpty()) continue;
            String id = "legacy-" + UUID.nameUUIDFromBytes((i + ":" + texto).getBytes(StandardCharsets.UTF_8));
            // Se conserva el texto original: no se inventan fechas ni IDs de Firebase.
            filas.add(new OrdenLocal(uid, id, lineas.length - i, "", "", texto));
        }
        dao.insertarAnteriores(filas);
        // Sólo se elimina tras la inserción exitosa. IGNORE evita duplicados si la app se interrumpe.
        prefs.edit().remove(clave).apply();
    }

    public void consultar(String uid, Resultado callback) {
        ejecutar(uid, null, callback);
    }

    public void registrar(OrdenLocal orden, Resultado callback) {
        ejecutar(orden.uid, orden, callback);
    }

    private void ejecutar(String uid, OrdenLocal orden, Resultado callback) {
        IO.execute(() -> {
            try {
                OrdenDao dao = HistorialDatabase.obtener(app).ordenes();
                migrarPreferencias(uid, dao);
                if (orden != null) dao.insertar(orden);
                List<OrdenLocal> filas = dao.consultar(uid);
                MAIN.post(() -> callback.completar(filas, null));
            } catch (Exception error) {
                MAIN.post(() -> callback.completar(new ArrayList<>(), "No se pudo acceder al historial local."));
            }
        });
    }
}
