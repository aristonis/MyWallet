package org.aristonis.mywallet.ui.debt

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.aristonis.mywallet.ui.icons.WalletIcons
import org.aristonis.mywallet.ui.theme.WalletTheme

private val AVATAR_MIN_SIZE = 40.dp

/** One person in the list: who, what they come to, and a chevron. The whole row opens the person. */
@Composable
internal fun PersonListRow(person: DebtPersonRow, onOpen: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = WalletTheme.dimensions.minTouchTarget)
            .clickable(role = Role.Button) { onOpen(person.key) }
            .testTag(DebtsTestTags.person(person.key))
            .padding(vertical = WalletTheme.dimensions.relatedGap),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WalletTheme.dimensions.relatedGap),
    ) {
        DebtAvatar(person.name)
        Text(debtRowHeadline(person.name), modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium)
        PersonNetText(person.net, MaterialTheme.typography.titleMedium,
            Modifier.weight(1f, fill = false).testTag(DebtsTestTags.personNet(person.key)))
        // The row already says it opens; the chevron is decoration.
        Icon(WalletIcons.Forward, contentDescription = null)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** The first letter of the name in a circle; it grows with the text instead of clipping it. */
@Composable
internal fun DebtAvatar(name: String) {
    val initial = name.trim().codePoints().findFirst().let { if (it.isPresent) String(Character.toChars(it.asInt)) else "" }
    Box(
        Modifier.defaultMinSize(AVATAR_MIN_SIZE, AVATAR_MIN_SIZE).clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(initial.uppercase(), style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
