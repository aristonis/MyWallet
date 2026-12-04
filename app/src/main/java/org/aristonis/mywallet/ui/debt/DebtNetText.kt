package org.aristonis.mywallet.ui.debt

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import org.aristonis.mywallet.ui.theme.WalletTheme

/** Lets a UI test read the tones a net was drawn in, since a colour cannot be asserted from semantics. */
internal val DebtTonesKey = SemanticsPropertyKey<List<DebtTone>>("DebtTones")
private var SemanticsPropertyReceiver.debtTones by DebtTonesKey

/** The app's own tokens: income green for money owed to the user, expense red for money they owe. */
@Composable
internal fun DebtTone.color(): Color = when (this) {
    DebtTone.POSITIVE -> WalletTheme.colors.income
    DebtTone.NEGATIVE -> WalletTheme.colors.expense
    DebtTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * A person's net, each part in its own tone. Like every amount it is laid out left-to-right so a
 * sign and number never reorder under an Arabic locale; the text wraps instead of clipping.
 */
@Composable
internal fun PersonNetText(
    net: PersonNet,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.End,
) {
    val colors = net.parts.map { it.tone.color() }
    val separatorColor = DebtTone.NEUTRAL.color()
    val text = buildAnnotatedString {
        net.parts.forEachIndexed { index, part ->
            if (index > 0) withStyle(SpanStyle(color = separatorColor)) { append(NET_SEPARATOR) }
            withStyle(SpanStyle(color = colors[index])) { append(part.text) }
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Text(
            text = text,
            style = style.copy(fontFeatureSettings = TABULAR_FIGURES),
            textAlign = textAlign,
            modifier = modifier.semantics { debtTones = net.parts.map { it.tone } },
        )
    }
}

/** A single signed amount in its tone, drawn the same way. */
@Composable
internal fun SignedMoneyText(amount: DebtSignedText, style: TextStyle, modifier: Modifier = Modifier) =
    PersonNetText(PersonNet(listOf(amount)), style, modifier)

private const val TABULAR_FIGURES = "tnum"
