package bi.tapay.platform.cartography.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import bi.tapay.platform.cartography.CartoVM

/**
 * Onglet Aide / À propos : affiche le résumé de la cartographie,
 * les règles de sécurité locale et un bouton pour verrouiller / se déconnecter.
 */
@Composable
fun HelpScreen(
    vm: CartoVM,
    onLogout: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "🗺️ Cartographie de la ligne en cours : traçage des points d'arrêt, calcul des distances GPS et structuration fluide du réseau de transport.",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Hint(
                "Sécurité & hors-ligne : les données sont chiffrées localement, liées à cet appareil et synchronisées dès que le réseau revient. " +
                        "Conservez votre phrase de récupération de 12 mots pour changer de téléphone."
            )
        }

        // Verrouille la session locale et retourne vers l'écran d'authentification via CartoRoot
        OutlinedButton(
            onClick = {
                vm.lockSession()
                onLogout()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            )
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = "Déconnexion",
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Se déconnecter",
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}