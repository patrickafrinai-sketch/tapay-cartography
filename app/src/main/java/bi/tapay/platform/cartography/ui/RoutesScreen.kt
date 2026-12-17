package bi.tapay.platform.cartography.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import bi.tapay.platform.cartography.CartoVM
import bi.tapay.platform.cartography.data.BusRoute
import bi.tapay.platform.cartography.data.BusStop
import bi.tapay.platform.cartography.domain.RouteRules
import java.util.Locale

@SuppressLint("MissingPermission")
private fun requestRouteLocation(
    context: Context,
    onLoading: (Boolean) -> Unit,
    onSuccess: (Double, Double) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    val lm = context.getSystemService(LocationManager::class.java)
    if (lm == null) {
        onError("Service GPS indisponible.")
        return {}
    }

    val isGpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    val isNetEnabled = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

    if (!isGpsEnabled && !isNetEnabled) {
        onError("Activez la localisation (GPS) dans les paramètres.")
        return {}
    }

    onLoading(true)

    val cached = lm.getProviders(true)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }

    if (cached != null && (System.currentTimeMillis() - cached.time) < 120_000) {
        onSuccess(cached.latitude, cached.longitude)
    }

    val provider = if (isGpsEnabled) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val signal = CancellationSignal()
        lm.getCurrentLocation(provider, signal, context.mainExecutor) { loc: Location? ->
            onLoading(false)
            if (loc != null) {
                onSuccess(loc.latitude, loc.longitude)
            } else if (cached != null) {
                onSuccess(cached.latitude, cached.longitude)
            } else {
                onError("Signal GPS faible : placez-vous à ciel ouvert.")
            }
        }
        return { signal.cancel() }
    } else {
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onLoading(false)
                onSuccess(location.latitude, location.longitude)
                lm.removeUpdates(this)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
            override fun onProviderDisabled(provider: String) {
                onLoading(false)
                onError("Le GPS a été désactivé.")
            }
        }
        @Suppress("DEPRECATION")
        lm.requestSingleUpdate(provider, listener, null)
        return { lm.removeUpdates(listener) }
    }
}

@SuppressLint("MissingPermission")
fun requestFreshLocationForRoute(
    context: Context,
    onLoading: (Boolean) -> Unit,
    onSuccess: (Double, Double) -> Unit,
    onError: (String) -> Unit
): () -> Unit {
    return requestRouteLocation(context, onLoading, onSuccess, onError)
}

/**
 * Écran principal des Lignes de bus (RoutesScreen).
 * Affiche le tableau récapitulatif des lignes et gère l'ouverture des formulaires et modaux en plein écran.
 */
@Composable
fun RoutesScreen(vm: CartoVM, openStops: (String) -> Unit) {
    var edit by remember { mutableStateOf<BusRoute?>(null) }
    var creating by remember { mutableStateOf(false) }
    var routeCodeForNewStop by remember { mutableStateOf<String?>(null) }
    var stopToEdit by remember { mutableStateOf<BusStop?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // En-tête épuré avec le bouton "Nouvelle ligne"
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { creating = true },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandGreen,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp)
                ) {
                    Text(
                        text = "Nouvelle ligne",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // En-tête du Tableau
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Départ",
                        modifier = Modifier.weight(1.2f),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Arrivée",
                        modifier = Modifier.weight(1.2f),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Actions",
                        modifier = Modifier.width(140.dp),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Lignes du tableau
        items(vm.routes.size, key = { vm.routes[it].busRouteId }) { i ->
            val r = vm.routes[i]
            val allStops = vm.stopsOf(r.routeCode)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openStops(r.routeCode) },
                color = if (i % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Colonne Départ
                    Column(modifier = Modifier.weight(1.2f).padding(end = 4.dp)) {
                        Text(
                            text = r.startingRoute,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Colonne Arrivée
                    Column(modifier = Modifier.weight(1.2f).padding(end = 4.dp)) {
                        Text(
                            text = r.arrivalRoute,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${allStops.size} arrêts • ${r.routeKilometer} km",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Colonne Actions : Bouton d'édition et badge "Arrêt"
                    Row(
                        modifier = Modifier.width(140.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { edit = r },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Modifier la ligne",
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.width(4.dp))

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { routeCodeForNewStop = r.routeCode },
                            color = BrandGreen.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = BrandGreen
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Arrêt",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = BrandGreen
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating) {
        RouteDialog(vm, null) { creating = false }
    }

    edit?.let { routeToEdit ->
        RouteDialog(vm, routeToEdit) { edit = null }
    }

    routeCodeForNewStop?.let { code ->
        StopDialog(vm, null, code) { routeCodeForNewStop = null }
    }

    stopToEdit?.let { stop ->
        StopDialog(vm, stop, stop.routeCode) { stopToEdit = null }
    }
}

/**
 * Formulaire d'ajout ou de modification d'une ligne en mode PLEIN ÉCRAN.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteDialog(vm: CartoVM, route: BusRoute?, close: () -> Unit) {
    val context = LocalContext.current
    val code = remember { route?.routeCode ?: RouteRules.suggestRouteCode(vm.routes) }

    var startName by remember { mutableStateOf(route?.startingRoute ?: "") }
    var startLat by remember { mutableStateOf(route?.startingLatitude?.toString() ?: "") }
    var startLng by remember { mutableStateOf(route?.startingLongitude?.toString() ?: "") }

    var arrivalName by remember { mutableStateOf(route?.arrivalRoute ?: "") }
    var arrivalLat by remember { mutableStateOf(route?.arrivalLatitude?.toString() ?: "") }
    var arrivalLng by remember { mutableStateOf(route?.arrivalLongitude?.toString() ?: "") }

    var err by remember { mutableStateOf<String?>(null) }
    var isLocatingStart by remember { mutableStateOf(false) }
    var isLocatingArrival by remember { mutableStateOf(false) }

    val startPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            requestRouteLocation(
                context,
                { isLocatingStart = it },
                { lat, lng ->
                    startLat = String.format(Locale.US, "%.6f", lat)
                    startLng = String.format(Locale.US, "%.6f", lng)
                },
                { err = it }
            )
        } else {
            err = "Permission GPS refusée pour le départ."
        }
    }

    val arrivalPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            requestRouteLocation(
                context,
                { isLocatingArrival = it },
                { lat, lng ->
                    arrivalLat = String.format(Locale.US, "%.6f", lat)
                    arrivalLng = String.format(Locale.US, "%.6f", lng)
                },
                { err = it }
            )
        } else {
            err = "Permission GPS refusée pour l'arrivée."
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (route == null) "Nouvelle Ligne de Bus" else "Modifier la Ligne",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = close) {
                            Icon(imageVector = Icons.Filled.Close, contentDescription = "Fermer")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // CARTE SECTION DÉPART
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = " Point de Départ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen
                        )

                        OutlinedTextField(
                            value = startName,
                            onValueChange = { startName = it },
                            label = { Text("Nom du départ (ex. Gitega)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )

                        OutlinedButton(
                            onClick = {
                                val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    requestRouteLocation(
                                        context,
                                        { isLocatingStart = it },
                                        { lat, lng ->
                                            startLat = String.format(Locale.US, "%.6f", lat)
                                            startLng = String.format(Locale.US, "%.6f", lng)
                                        },
                                        { err = it }
                                    )
                                } else {
                                    startPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                }
                            },
                            enabled = !isLocatingStart,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            if (isLocatingStart) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Recherche GPS...")
                            } else {
                                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Capturer la position GPS actuelle")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = startLat,
                                onValueChange = { startLat = it },
                                label = { Text("Latitude") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                            OutlinedTextField(
                                value = startLng,
                                onValueChange = { startLng = it },
                                label = { Text("Longitude") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }

                // CARTE SECTION ARRIVÉE
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "🏁 Point d'Arrivée",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen
                        )

                        OutlinedTextField(
                            value = arrivalName,
                            onValueChange = { arrivalName = it },
                            label = { Text("Nom de l'arrivée (ex. Bujumbura)") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )

                        OutlinedButton(
                            onClick = {
                                val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                                if (hasPerm) {
                                    requestRouteLocation(
                                        context,
                                        { isLocatingArrival = it },
                                        { lat, lng ->
                                            arrivalLat = String.format(Locale.US, "%.6f", lat)
                                            arrivalLng = String.format(Locale.US, "%.6f", lng)
                                        },
                                        { err = it }
                                    )
                                } else {
                                    arrivalPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                                }
                            },
                            enabled = !isLocatingArrival,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            if (isLocatingArrival) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Recherche GPS...")
                            } else {
                                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Capturer la position GPS actuelle")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = arrivalLat,
                                onValueChange = { arrivalLat = it },
                                label = { Text("Latitude") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                            OutlinedTextField(
                                value = arrivalLng,
                                onValueChange = { arrivalLng = it },
                                label = { Text("Longitude") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }

                err?.let { message ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Bouton d'enregistrement fixé tout en bas
                Button(
                    onClick = {
                        vm.saveRoute(route, code, startName, arrivalName) { e: String? ->
                            if (e == null) close() else err = e
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                ) {
                    Text(
                        text = "Enregistrer la ligne",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

/**
 * Formulaire d'ajout ou de modification d'un arrêt en mode PLEIN ÉCRAN
 * (Aligné sur le même design élégant que le formulaire des lignes).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopDialog(vm: CartoVM, stop: BusStop?, routeCode: String, close: () -> Unit) {
    val context = LocalContext.current
    val code = remember { stop?.busStopCode ?: RouteRules.suggestStopCode(routeCode, vm.stopsOf(routeCode)) }

    var name by remember { mutableStateOf(stop?.busStopName ?: "") }
    var lat by remember { mutableStateOf(stop?.latitude?.toString() ?: "") }
    var lng by remember { mutableStateOf(stop?.longitude?.toString() ?: "") }
    var fare by remember { mutableStateOf(stop?.fare?.toInt()?.toString() ?: "0") }
    var err by remember { mutableStateOf<String?>(null) }
    var isLocating by remember { mutableStateOf(false) }
    var cancelLocationRequest by remember { mutableStateOf<(() -> Unit)?>(null) }

    val triggerGps: () -> Unit = {
        err = null
        cancelLocationRequest?.invoke()
        cancelLocationRequest = requestFreshLocationForRoute(
            context = context,
            onLoading = { loading -> isLocating = loading },
            onSuccess = { newLat, newLng ->
                lat = String.format(Locale.US, "%.6f", newLat)
                lng = String.format(Locale.US, "%.6f", newLng)
                err = null
            },
            onError = { errorMsg -> err = errorMsg }
        )
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            triggerGps()
        } else {
            err = "Autorisation GPS refusée."
        }
    }

    DisposableEffect(Unit) {
        if (stop == null) {
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

            if (hasPerm) {
                triggerGps()
            } else {
                permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
        onDispose {
            cancelLocationRequest?.invoke()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (stop == null) "Ajouter un Nouvel Arrêt" else "Modifier l'Arrêt",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = close) {
                            Icon(imageVector = Icons.Filled.Close, contentDescription = "Fermer")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // CARTE INFORMATIONS DE L'ARRÊT
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = " Détails de l'Arrêt",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen
                        )

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Nom officiel de l'arrêt") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp)
                        )

                        OutlinedTextField(
                            value = fare,
                            onValueChange = { text -> fare = text.filter { char -> char.isDigit() } },
                            label = { Text("Tarif cumulé (BIF)") },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            supportingText = { Text("Entrez 0 pour le premier arrêt") }
                        )
                    }
                }

                // CARTE GOLOCALISATION GPS
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = " Coordonnées GPS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = BrandGreen
                        )

                        OutlinedButton(
                            onClick = { permLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
                            enabled = !isLocating,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            if (isLocating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Recherche GPS...")
                            } else {
                                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Capturer la position GPS actuelle")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = lat,
                                onValueChange = { lat = it },
                                label = { Text("Latitude") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                            OutlinedTextField(
                                value = lng,
                                onValueChange = { lng = it },
                                label = { Text("Longitude") },
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp)
                            )
                        }
                    }
                }

                err?.let { message ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Bouton d'enregistrement fixé tout en bas
                Button(
                    onClick = {
                        vm.saveStop(
                            stop,
                            routeCode,
                            code,
                            name,
                            lat.replace(',', '.').toDoubleOrNull(),
                            lng.replace(',', '.').toDoubleOrNull(),
                            fare.toDoubleOrNull() ?: 0.0
                        ) { error ->
                            if (error == null) close() else err = error
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandGreen,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                ) {
                    Text(
                        text = "Enregistrer l'arrêt",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}