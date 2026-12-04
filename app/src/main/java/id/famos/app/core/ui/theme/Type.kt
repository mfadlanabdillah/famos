package id.famos.app.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import id.famos.app.R

/** Display and body face: a tight grotesk that reads like printed office stock. */
val Archivo = FontFamily(
    Font(R.font.archivo_regular, FontWeight.Normal),
    Font(R.font.archivo_medium, FontWeight.Medium),
    Font(R.font.archivo_semibold, FontWeight.SemiBold),
    Font(R.font.archivo_bold, FontWeight.Bold),
)

/** Figures, dates and typed labels: a mono with enough weight to hold a column. */
val ChivoMono = FontFamily(
    Font(R.font.chivo_mono_regular, FontWeight.Normal),
    Font(R.font.chivo_mono_bold, FontWeight.Bold),
)

/** Balance and other ledger figures. */
val HeroTextStyle = TextStyle(
    fontFamily = ChivoMono,
    fontSize = 28.sp,
    lineHeight = 32.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.5).sp,
)

/** Money, dates and document metadata that must align in a column. */
val MonoTextStyle = TextStyle(
    fontFamily = ChivoMono,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    fontWeight = FontWeight.Normal,
    fontFeatureSettings = "tnum",
)

/** Rupiah figures: tabular Archivo so decimal separators stay tight at any size. */
val MoneyTextStyle = TextStyle(
    fontFamily = Archivo,
    fontSize = 14.sp,
    lineHeight = 19.sp,
    fontWeight = FontWeight.Bold,
    fontFeatureSettings = "tnum",
    letterSpacing = (-0.15).sp,
)

/** Small typed label, like the printed caption on a file tab. */
val FileLabelStyle = TextStyle(
    fontFamily = Archivo,
    fontSize = 10.sp,
    lineHeight = 14.sp,
    fontWeight = FontWeight.Bold,
    letterSpacing = 0.8.sp,
)

private fun Typography.withArchivo() = copy(
    displayLarge = displayLarge.copy(fontFamily = Archivo),
    displayMedium = displayMedium.copy(fontFamily = Archivo),
    displaySmall = displaySmall.copy(fontFamily = Archivo),
    headlineLarge = headlineLarge.copy(fontFamily = Archivo),
    headlineMedium = headlineMedium.copy(fontFamily = Archivo),
    headlineSmall = headlineSmall.copy(fontFamily = Archivo),
    titleLarge = titleLarge.copy(fontFamily = Archivo),
    titleMedium = titleMedium.copy(fontFamily = Archivo),
    titleSmall = titleSmall.copy(fontFamily = Archivo),
    bodyLarge = bodyLarge.copy(fontFamily = Archivo),
    bodyMedium = bodyMedium.copy(fontFamily = Archivo),
    bodySmall = bodySmall.copy(fontFamily = Archivo),
    labelLarge = labelLarge.copy(fontFamily = Archivo),
    labelMedium = labelMedium.copy(fontFamily = Archivo),
    labelSmall = labelSmall.copy(fontFamily = Archivo),
)

val FamosTypography: Typography = Typography().withArchivo().copy(
    headlineMedium = HeroTextStyle,
    headlineSmall = TextStyle(fontFamily = Archivo, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = Archivo, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = Archivo, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = FileLabelStyle,
    bodyLarge = TextStyle(fontFamily = Archivo, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = Archivo, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = Archivo, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontFamily = Archivo, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontFamily = Archivo, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = Archivo, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
)
