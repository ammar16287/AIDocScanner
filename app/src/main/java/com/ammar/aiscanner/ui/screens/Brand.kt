package com.ammar.aiscanner.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.Note
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ammar.aiscanner.R
import com.ammar.aiscanner.ui.theme.Brand

/** The app logo: launcher foreground on the brand gradient, as a rounded square. */
@Composable
fun BrandLogo(size: Dp, modifier: Modifier = Modifier, elevation: Dp = 0.dp) {
    val shape = RoundedCornerShape(size * 0.28f)
    Box(
        modifier
            .size(size)
            .shadow(elevation, shape)
            .clip(shape)
            .background(Brand.gradient),
        contentAlignment = Alignment.Center
    ) {
        // The foreground is drawn for a 108dp canvas with a 72dp visible area; scale so it fills the tile.
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = "AI Doc Scanner logo",
            modifier = Modifier.requiredSize(size * 1.75f)
        )
    }
}

/** White card with a hairline border, used for content cards across the app. */
@Composable
fun appCardColors() = androidx.compose.material3.CardDefaults.cardColors(
    containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLowest
)

@Composable
fun appCardBorder() = androidx.compose.foundation.BorderStroke(
    1.dp, androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant
)

/** "272600.00" -> "272,600.00"; leaves non-numbers as they are. */
fun formatAmount(raw: String): String =
    raw.toDoubleOrNull()?.let { "%,.2f".format(java.util.Locale.US, it) } ?: raw

/** Icon and accent colour per document category, used on cards and chips. */
data class CategoryStyle(val icon: ImageVector, val color: Color)

fun categoryStyle(category: String): CategoryStyle = when (category) {
    "Receipt" -> CategoryStyle(Icons.Default.ReceiptLong, Color(0xFF12A36B))
    "Invoice" -> CategoryStyle(Icons.Default.RequestQuote, Color(0xFF0E8FB8))
    "ID Card" -> CategoryStyle(Icons.Default.Badge, Color(0xFFE0663A))
    "Business Card" -> CategoryStyle(Icons.Default.ContactPage, Color(0xFF8B5CF6))
    "Contract" -> CategoryStyle(Icons.Default.Gavel, Color(0xFFB2465F))
    "Letter" -> CategoryStyle(Icons.Default.Mail, Color(0xFF3A7BD5))
    "Form" -> CategoryStyle(Icons.AutoMirrored.Filled.Article, Color(0xFFCC8A00))
    "Notes" -> CategoryStyle(Icons.AutoMirrored.Filled.Note, Color(0xFF6E7A00))
    else -> CategoryStyle(Icons.Default.Description, Color(0xFF4D5BF5))
}

/** Small tinted badge with the category icon. */
@Composable
fun CategoryIcon(category: String, size: Dp = 28.dp) {
    val s = categoryStyle(category)
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.3f))
            .background(s.color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Icon(s.icon, null, Modifier.size(size * 0.6f), tint = s.color)
    }
}
