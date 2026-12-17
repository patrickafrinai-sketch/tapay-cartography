package bi.tapay.platform.cartography.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val Light = lightColorScheme(primary = BrandGreen, secondary = BrandGold, background = Color(0xFFF4F7F6), surface = Color.White, onPrimary = Color.White,
    primaryContainer = Color(0xFFD6F2E3), surfaceVariant = Color(0xFFE6EEE9))
private val Dark = darkColorScheme(primary = Color(0xFF3DDC97), onPrimary = Color(0xFF00391F), secondary = BrandGold, background = Color(0xFF0E1B2C), surface = Color(0xFF16263B))
private val base = Typography()
private val typo = base.copy(headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold), titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold), titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold))

@Composable fun CartoTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (dark) Dark else Light, typography = typo,
    shapes = Shapes(small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(28.dp)), content = content)
