# E3 — Maquetado y desarrollo de aplicación móvil
BlendIoT / CESBA Querétaro / Ingeniería en Sistemas Computacionales
Docente: Badi Uriel Hernandez Gomez
Integrantes: Daniel Florencio Rodriguez, Santiago Vallin Asomoza y Eduardo Reyna Muñoz.
Versión Android 3.0 (versionCode 3); applicationId com.ejemplo.dispensador.

## Funciones de esta entrega
- Interfaz Android nativa Kotlin, selección de las tres mezclas, preparación y cancelación, sensor de vaso y telemetría de bombas mediante listeners de Firebase Realtime Database.
- Room 2.8.4, módulo Java-only :historial con Entity OrdenLocal, DAO, RoomDatabase y acceso en segundo plano. Llave compuesta UID + id; consulta de las últimas 100 órdenes por UID, ordenadas por fecha; sin duplicados. La tabla conserva las confirmaciones locales y migra, una sola vez por cuenta, las líneas del historial de preferencias previo (con su texto original).
- Historial local visible desde "Ver historial local" y resumen en la pantalla principal; puede consultarse sin conexión mientras exista una sesión local de Firebase.
- Banner persistente, Snackbar, Toasts y diálogo de confirmación. Dos canales de notificaciones Android: alarmas críticas y avisos de preparación, con sonido conforme al permiso y la configuración del teléfono.
- Alertas por pérdida de conexión o señal reciente, acceso restringido, control remoto deshabilitado, retiro del vaso durante preparación, cancelación, ausencia de confirmación y finalización. Las alertas surgen de transiciones observadas mientras la app está abierta, no de un servicio de monitoreo en segundo plano. No se promete recepción con la app cerrada; no incluye FCM ni requiere plan de pago.
- El registro es de órdenes confirmadas por el Arduino observadas por la app; una orden ACEPTADO no demuestra que el líquido se haya entregado. No representa un historial central ni una medición de volumen.

## Instalación en Android Studio
1. Conserva el proyecto original y el APK que ya funcionaba.
2. Descomprime el ZIP y abre BlendIoT_Android_E3 (carpeta que contiene settings.gradle.kts).
3. Usa las mismas versiones del entorno probadas por el equipo: AGP 9.3.3, Gradle 9.5.0, Kotlin 2.4.20, compileSdk 37.1, targetSdk 36, minSdk 24 y JDK 21 para Gradle. Room se agrega como módulo de Java puro, con annotationProcessor, sin cambiar la configuración Kotlin del módulo app.
4. Sync Project with Gradle Files, Build > Make Project o ejecutar ./gradlew :app:assembleDebug. Acepta la descarga de Room y sus dependencias si el IDE las solicita.
5. Ejecuta con Run en tu dispositivo. Si el APK instalado está firmado con una clave release distinta a la debug, no lo desinstales si quieres preservar datos: genera un APK release firmado con la misma clave original y actualízalo. No incluyas ni compartas esa clave ni sus contraseñas.
6. Inicia sesión con tu usuario autorizado. Presiona "Activar avisos sonoros" y concede POST_NOTIFICATIONS si Android lo solicita. Revisa el sonido y los canales en configuración de Android. El usuario puede deshabilitar sonido o permiso; los avisos en pantalla permanecen.
7. No es necesario recargar las placas ni modificar Firebase. Se conservan el google-services.json del proyecto y las reglas de referencia del respaldo; no vuelvas a publicarlas para instalar esta app.

## Pruebas y capturas (E3)
Prueba primero selección sin servicio físico; supervisa cualquier preparación con agua, no para consumo.
1. Captura 01_Pantalla_principal.png: tras iniciar sesión, muestra estado conectado, vaso, selección y controles.
2. Selecciona una mezcla y espera la confirmación física. Cambia a otra, espera confirmación. Abre "Ver historial local": captura 02_Historial_Room.png con las órdenes reales.
3. Desconecta Wi-Fi y datos del teléfono, espera el aviso y abre el historial sin conexión. Captura opcional 03_Historial_offline.png. Reconecta después.
4. Coloca el vaso y prepara con supervisión, espera FINALIZADO. Captura Snackbar/banner o notificación de bebida lista. Puedes mostrar una cancelación supervisada en otra prueba.
5. Retira el vaso estando en menú, o inicia una prueba supervisada y retíralo durante preparación. Captura 04_Alerta.png; la protección física de Arduino debe cancelar la preparación. Si hay alerta de pérdida de enlace, verifica físicamente el equipo antes de continuar.
6. Baja la cortina de notificaciones y captura 05_Notificacion.png. Comprueba que el canal suene si el teléfono lo permite. Oculta correos/UID de cuentas personales en imagen cuando corresponda.
7. Reinicia la app después de confirmar órdenes y verifica que el historial siga disponible. Para verificar la separación de cuentas inicia sesión con otra cuenta de prueba autorizada. No es necesario borrar datos.

## Pruebas automatizadas
./gradlew :app:testDebugUnitTest
./gradlew :historial:connectedDebugAndroidTest
La segunda requiere emulador o dispositivo conectado. La prueba instrumentada verifica Room en memoria, aislamiento por usuario, orden descendente y deduplicación.
Estado: código y archivos revisados, sin comprobación de compilación ni ejecución en este entorno; el intento de Gradle no pudo descargar su distribución y no hay SDK Android instalado. Compilar y verificar en tu equipo antes de entregar.

## Repositorio GitHub (rama android-studio)
Se entrega código fuente listo para subir; no hay enlace remoto creado por este ZIP.
1. En GitHub crea un repositorio nuevo PRIVADO vacío (sin README inicial) o utiliza tu repositorio existente mediante una carpeta clonada y una rama separada.
2. En un repo nuevo, abre terminal dentro de BlendIoT_Android_E3:
   git init -b android-studio
   git add .
   git commit -m "E3: aplicacion Android BlendIoT con Room y alertas"
   git remote add origin https://github.com/TU_USUARIO/TU_REPOSITORIO.git
   git push -u origin android-studio
3. Si ya tienes repo del equipo, no sobrescribas ramas existentes: crea android-studio desde una copia de trabajo clonada, incorpora el proyecto y realiza commit y push.
4. Invita al profesor como colaborador si la visibilidad es privada; comparte el enlace real a la rama:
   https://github.com/TU_USUARIO/TU_REPOSITORIO/tree/android-studio
   Sustituye ambos marcadores.
5. No subas claves de firma, contraseñas Firebase, claves de servicio ni archivos local.properties. El google-services.json incluido corresponde a la configuración cliente del proyecto, no es una clave de servicio. Las reglas de RTDB y Firebase Auth deben permanecer activas.

## Contrato del sistema sin cambios
SELECT / START con bebida 1, 2 o 3; STOP con bebida 0. Se mantienen transacciones, timestamps, validación de telemetría y confirmación por idComando/idConfirmado del firmware V3. No hay reenvío automático de órdenes. La app no modifica tiempos de bombas ni protecciones físicas.
