package bi.tapay.platform.cartography.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ===== TAPAY design kit (identique dans les 3 applications) =====
val BrandGreen = Color(0xFF0B7A4B)
val BrandGreenLight = Color(0xFF14B06B)
val BrandGold = Color(0xFFF5A623)
val BrandBrush get() = Brush.linearGradient(listOf(BrandGreen, BrandGreenLight))

/** En-tête de page : dégradé vert, cercles décoratifs, logo dans une pastille. */
@Composable
fun HeroHeader(title: String, subtitle: String, icon: ImageVector) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(BrandBrush, RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
            .padding(top = 56.dp, bottom = 60.dp)
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                Color.White.copy(alpha = .08f),
                radius = size.width * .38f,
                center = Offset(size.width * .98f, 0f)
            )
            drawCircle(
                Color.White.copy(alpha = .06f),
                radius = size.width * .28f,
                center = Offset(0f, size.height * .9f)
            )
        }
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                Modifier
                    .size(76.dp)
                    .background(Color.White.copy(alpha = .18f), CircleShape),
                Alignment.Center
            ) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(42.dp))
            }
            Text(
                title,
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Text(
                subtitle,
                color = Color.White.copy(alpha = .9f),
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Carte flottante qui contient les formulaires (à placer avec offset(y = -32.dp) sous HeroHeader). */
@Composable
fun FormCard(content: @Composable ColumnScope.() -> Unit) = ElevatedCard(
    Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(28.dp),
    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 8.dp)
) {
    Column(
        Modifier.padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color = BrandGreen, size: Dp = 44.dp) = Box(
    Modifier
        .size(size)
        .background(tint.copy(alpha = .13f), CircleShape),
    Alignment.Center
) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(size * .55f))
}

@Composable
fun ActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0
) = Column(
    modifier
        .clip(RoundedCornerShape(20.dp))
        .background(MaterialTheme.colorScheme.surface)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 14.dp, horizontal = 4.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Box(contentAlignment = Alignment.TopEnd) {
        IconBadge(icon)
        if (badgeCount > 0) {
            Badge(containerColor = BrandGold, contentColor = Color.Black) {
                Text(if (badgeCount > 99) "99+" else badgeCount.toString())
            }
        }
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        textAlign = TextAlign.Center
    )
}

@Composable
fun GradientButton(
    text: String,
    enabled: Boolean = true,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onClick: () -> Unit
) = Box(
    modifier
        .height(54.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(if (enabled) BrandBrush else SolidColor(Color.Gray.copy(alpha = .35f)))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    Alignment.Center
) {
    Text(
        text,
        color = Color.White,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
}

@Composable
fun Avatar(name: String) {
    val ini = name.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "T" }
    Box(
        Modifier
            .size(64.dp)
            .background(BrandBrush, CircleShape),
        Alignment.Center
    ) {
        Text(
            ini,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Black
        )
    }
}