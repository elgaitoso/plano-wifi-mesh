# Plano WiFi

App Android para ubicar bien el router, los nodos mesh, los repetidores y los access points de una vivienda de hasta 3 plantas.

- Dibujás la casa (paredes y losas por material) y ubicás los equipos.
- Mapa de calor **calculado** que se actualiza mientras arrastrás cada equipo.
- Mapa de calor **medido**: la app lee la señal real del celular mientras recorrés la casa.
- Evalúa el enlace entre nodos, calibra el modelo con las mediciones y propone la mejor ubicación.

## Instalar en el celular

1. Abrí este repositorio desde el navegador del celular, con tu usuario de GitHub.
2. Entrá a **Releases** y descargá `PlanoWiFi.apk` de la versión más nueva.
3. Abrí el archivo y aceptá instalar desde esa fuente.
4. La primera vez, la app pide el permiso de **ubicación precisa**: Android lo exige para leer las redes WiFi. La ubicación del celular tiene que estar encendida.

Cada versión nueva se instala encima de la anterior y conserva el plano.

## Cómo se compila

Cada cambio en la rama `main` dispara el flujo **Compilar APK** (pestaña Actions), que genera el APK y lo publica en Releases. No hace falta Android Studio.

## Estructura

- `app/src/main/assets/index.html`: el planificador completo (interfaz, modelo de señal, optimizador).
- `app/src/main/java/ar/planowifi/mesh/MainActivity.java`: lectura del WiFi del celular y permisos.
