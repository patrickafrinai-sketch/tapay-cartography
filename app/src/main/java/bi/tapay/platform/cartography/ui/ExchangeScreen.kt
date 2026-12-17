package bi.tapay.platform.cartography.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import bi.tapay.platform.cartography.CartoVM
import bi.tapay.platform.cartography.sync.SyncBanner
import bi.tapay.platform.cartography.sync.SyncCard

/** ONGLET ÉCHANGE : Synchronisation hors-ligne / serveur. */
@Composable
fun ExchangeScreen(vm: CartoVM) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Échange", style = MaterialTheme.typography.titleLarge)
        SyncBanner(vm.sync)
        SyncCard(vm.sync)
        Hint(
            "Les modifications enregistrées hors ligne restent chiffrées localement et sont envoyées dès que la connexion est disponible. " +
                    "L'accès sur un autre appareil nécessite la phrase de récupération."
        )
    }
}