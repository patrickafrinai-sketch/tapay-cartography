package bi.tapay.platform.cartography.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import bi.tapay.platform.cartography.CartoVM
import bi.tapay.platform.cartography.data.BusStop
import bi.tapay.platform.cartography.domain.Geo

/**
 * ONGLET ARRÊTS : Tableau des arrêts avec actions (Modifier, Supprimer)
 * et prise en charge d'un défilement horizontal fluide.
 */
@Composable
fun StopsScreen(vm: CartoVM) {
    // États locaux pour gérer l'ouverture des fenêtres modales (modification / suppression)
    var editStop by remember { mutableStateOf<BusStop?>(null) }
    var stopToDelete by remember { mutableStateOf<BusStop?>(null) }

    val ligne = vm.selectedRouteCode
    val route = vm.routes.firstOrNull { r -> r.routeCode == ligne }
    val list = if (ligne == null) emptyList() else vm.stopsOf(ligne)
    val horizontalScrollState = rememberScrollState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Vérification si une ligne est sélectionnée
        if (route == null) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Hint("Veuillez d'abord créer ou sélectionner une ligne de bus dans l'onglet 'Lignes' pour configurer ses arrêts.")
                }
            }
            return@LazyColumn
        }

        // 2. Sélecteur horizontal des différentes lignes de bus disponibles
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    vm.routes.forEach { r ->
                        FilterChip(
                            selected = ligne == r.routeCode,
                            onClick = { vm.selectedRouteCode = r.routeCode },
                            label = { Text(r.routeCode, fontWeight = FontWeight.SemiBold) }
                        )
                    }
                }
            }
        }

        // 3. Tableau des arrêts avec défilement horizontal global
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(horizontalScrollState)
            ) {
                // En-tête du tableau
                Surface(
                    modifier = Modifier.width(600.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("N°", modifier = Modifier.width(40.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        Text("Arrêt et ligne", modifier = Modifier.width(240.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                        Text("Tarif", modifier = Modifier.width(130.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                        Text("Actions", modifier = Modifier.width(120.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                    }
                }

                // Lignes dynamiques du tableau (correspondant aux arrêts)
                list.forEachIndexed { i, s ->
                    val prev = list.getOrNull(i - 1)

                    Surface(
                        modifier = Modifier
                            .width(600.dp)
                            .padding(vertical = 2.dp),
                        color = if (i % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Indicateur de position (numéro d'ordre)
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${i + 1}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(Modifier.width(8.dp))

                                // Nom et code de l'arrêt
                                Column(modifier = Modifier.width(220.dp)) {
                                    Text(
                                        text = s.busStopName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Code : ${s.busStopCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                // Tarif appliqué à cet arrêt
                                Text(
                                    text = "${s.fare.toInt()} BIF",
                                    modifier = Modifier.width(130.dp),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.End
                                )

                                // Boutons d'action : Modification et Suppression
                                Row(
                                    modifier = Modifier.width(120.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Bouton Éditer
                                    IconButton(
                                        onClick = { editStop = s },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "Modifier",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Spacer(Modifier.width(4.dp))

                                    // Bouton Supprimer
                                    IconButton(
                                        onClick = { stopToDelete = s },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Delete,
                                            contentDescription = "Supprimer",
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))

                            // Affichage de la distance par rapport à l'arrêt précédent
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 38.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val distanceInfo = prev?.let {
                                    "À ${Geo.meters(it.latitude, it.longitude, s.latitude, s.longitude).toInt()} m du précédent"
                                } ?: "Point de départ initial"

                                Text(
                                    text = distanceInfo,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 4. Modale de modification d'un arrêt (correction des paramètres)
    editStop?.let { stop ->
        StopDialog(vm, stop, stop.routeCode) {
            editStop = null
        }
    }

    // 5. Boîte de dialogue (AlertDialog) pour confirmer la suppression définitive d'un arrêt
    stopToDelete?.let { stop ->
        AlertDialog(
            onDismissRequest = { stopToDelete = null },
            title = { Text("Confirmer la suppression", fontWeight = FontWeight.Bold) },
            text = { Text("Voulez-vous vraiment supprimer l'arrêt « ${stop.busStopName} » ?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteStop(stop) // Appel de la fonction de suppression dans le ViewModel
                        stopToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Supprimer", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { stopToDelete = null }) {
                    Text("Annuler")
                }
            }
        )
    }
}