package com.example.practica14

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.practica14.data.AppDatabase
import com.example.practica14.data.MarcadorEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

@Composable
fun MapaOSMScreen() {
    val context = LocalContext.current
    var permissionGranted by remember { mutableStateOf(false) }

    val db = remember { AppDatabase.getDatabase(context) }
    val marcadores by db.marcadorDao().obtenerTodos()
        .collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val handler = remember { Handler(Looper.getMainLooper()) }

    // Vector asset convertido a Bitmap (la librería exige Bitmap)
    val iconoRojo = ContextCompat.getDrawable(context, R.drawable.ic_person_red)?.let { drawable ->
        Bitmap.createBitmap(
            drawable.intrinsicWidth,
            drawable.intrinsicHeight,
            Bitmap.Config.ARGB_8888
        ).also { bitmap ->
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
        }
    }

    // Solicitar permiso de GPS
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        permissionGranted = isGranted
    }

    // Verificar el permiso al iniciar la aplicación
    LaunchedEffect(Unit) {
        if (
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            permissionGranted = true
        } else {
            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.OpenTopo)
                tileProvider.clearTileCache()
                setMultiTouchControls(true)
                controller.setZoom(17.0)
                controller.setCenter(GeoPoint(25.7905, -108.9875))
            }
        },
        update = { mapView ->
            if (permissionGranted && mapView.overlays.none { it is MyLocationNewOverlay }) {
                val locationOverlay =
                    MyLocationNewOverlay(GpsMyLocationProvider(context), mapView)

                // Reto Fase 1: icono de ubicación rojo
                iconoRojo?.let {
                    locationOverlay.setPersonIcon(it)
                    locationOverlay.setDirectionArrow(it, it)
                }

                locationOverlay.enableMyLocation()
                locationOverlay.enableFollowLocation()

                // Obliga a la cámara a viajar a la ubicación en el primer impacto de señal
                locationOverlay.runOnFirstFix {
                    mapView.post {
                        val currentLocation = locationOverlay.myLocation
                        if (currentLocation != null) {
                            mapView.controller.setZoom(17.0)
                            mapView.controller.setCenter(currentLocation)
                        }
                    }
                }

                mapView.overlays.add(locationOverlay)
            }

            // Reto Fase 2: renderizar los marcadores guardados en Room
            mapView.overlays.removeAll { it is Marker }
            marcadores.forEach { marcador ->
                mapView.overlays.add(Marker(mapView).apply {
                    position = GeoPoint(marcador.latitud, marcador.longitud)
                    title = marcador.titulo
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                })
            }

            // Long press: guardar la coordenada en Room
            var lastX = 0f
            var lastY = 0f
            val guardarMarcador = Runnable {
                val punto = mapView.projection.fromPixels(
                    lastX.toInt(),
                    lastY.toInt()
                ) as GeoPoint
                val titulo = "Marcador ${marcadores.size + 1}"
                scope.launch(Dispatchers.IO) {
                    db.marcadorDao().insertar(
                        MarcadorEntity(
                            latitud = punto.latitude,
                            longitud = punto.longitude,
                            titulo = titulo
                        )
                    )
                }
            }

            mapView.setOnTouchListener { _, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        lastX = event.x
                        lastY = event.y
                        handler.postDelayed(
                            guardarMarcador,
                            ViewConfiguration.getLongPressTimeout().toLong()
                        )
                    }

                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_MOVE,
                    MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(guardarMarcador)
                }
                false
            }

            mapView.invalidate()
        }
    )
}
