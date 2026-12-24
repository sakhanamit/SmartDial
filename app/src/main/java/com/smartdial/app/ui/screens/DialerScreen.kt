package com.smartdial.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartdial.app.domain.model.Contact
import com.smartdial.app.domain.model.T9MatchResult
import com.smartdial.app.ui.components.CallerAvatar
import com.smartdial.app.ui.components.formatDialQueryDisplay
import com.smartdial.app.ui.components.stripPhoneHyphens
import com.smartdial.app.ui.theme.LocalSmartDialColors

/**
 * Clean SmartDial T9 Keypad screen:
 * - No top search bar clutter.
 * - Contacts remain hidden until the user types at least one digit.
 * - Matching T9 contact suggestions appear cleanly above the typed number only while typing.
 * - Typed digits (hyphen-free) sit directly above the keypad numbers.
 * - Tapping a contact photo opens their Contact Card.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(
    query: String,
    matches: List<T9MatchResult>,
    hapticEnabled: Boolean,
    onAppendDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCallContact: (Contact) -> Unit,
    onCallNumber: (String) -> Unit,
    onMessageContact: (Contact) -> Unit,
    onAvatarClick: (Contact) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val colors = LocalSmartDialColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))

        // Upper area: empty open space until user dials; shows matching contacts only while typing
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (query.isNotEmpty() && matches.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(22.dp),
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 8.dp),
                        reverseLayout = false
                    ) {
                        items(matches, key = { it.contact.id }) { match ->
                            val contact = match.contact
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCallContact(contact) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CallerAvatar(
                                    name = contact.name,
                                    avatarKey = contact.avatarKey,
                                    cachedPhotoPath = contact.photoCachePath,
                                    size = 44.dp,
                                    onClick = { onAvatarClick(contact) }
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildHighlightedText(
                                            text = contact.name,
                                            ranges = match.matchedNameRanges,
                                            highlightColor = MaterialTheme.colorScheme.primary
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val cleanNum = stripPhoneHyphens(contact.phoneNumber)
                                    val extraSuffix = if (contact.additionalNumbers.isNotEmpty()) {
                                        " • +${contact.additionalNumbers.size}"
                                    } else ""
                                    Text(
                                        text = buildAnnotatedString {
                                            append(
                                                buildHighlightedText(
                                                    text = cleanNum,
                                                    ranges = match.matchedNumberRanges,
                                                    highlightColor = MaterialTheme.colorScheme.primary
                                                )
                                            )
                                            if (extraSuffix.isNotEmpty()) {
                                                append(extraSuffix)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onMessageContact(contact) },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Chat,
                                        contentDescription = "Message",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }

        // Typed number displayed cleanly (hyphen-free) directly above the keypad numbers
        if (query.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = formatDialQueryDisplay(query),
                    fontSize = if (query.length > 12) 26.sp else 32.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear number",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            Spacer(Modifier.height(10.dp))
        }

        // Crisp 3×4 T9 Keypad Card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(26.dp),
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val keypadRows = listOf(
                    listOf("1" to "∞", "2" to "ABC", "3" to "DEF"),
                    listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
                    listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ")
                )

                keypadRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { (digit, sub) ->
                            T9Key(
                                digit = digit,
                                letters = sub,
                                onClick = {
                                    if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onAppendDigit(digit)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Bottom row: *#, 0+, Backspace
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    T9Key(
                        digit = "*#",
                        letters = "",
                        isCompact = true,
                        onClick = {
                            if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAppendDigit("*")
                        },
                        onLongClick = { onAppendDigit("#") },
                        modifier = Modifier.weight(1f)
                    )
                    T9Key(
                        digit = "0",
                        letters = "+",
                        onClick = {
                            if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAppendDigit("0")
                        },
                        onLongClick = { onAppendDigit("+") },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .combinedClickable(
                                onClick = {
                                    if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBackspace()
                                },
                                onLongClick = {
                                    if (hapticEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onClear()
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Backspace",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Direct Call action pill button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 2.dp)
                        .height(50.dp)
                        .clip(RoundedCornerShape(25.dp))
                        .background(colors.acceptGreen)
                        .clickable {
                            if (query.isNotBlank()) {
                                onCallNumber(query)
                            }
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Call, contentDescription = "Dial", tint = Color.White, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (query.isEmpty()) "Call" else "Call ${formatDialQueryDisplay(query)}",
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun T9Key(
    digit: String,
    letters: String,
    isCompact: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(58.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = digit,
            fontSize = if (isCompact) 21.sp else 26.sp,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 28.sp
        )
        if (letters.isNotEmpty()) {
            Text(
                text = letters,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.8.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun buildHighlightedText(
    text: String,
    ranges: List<IntRange>,
    highlightColor: Color
) = buildAnnotatedString {
    if (ranges.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    var cursor = 0
    for (range in ranges) {
        val safeStart = range.first.coerceIn(cursor, text.length)
        val safeEnd = (range.last + 1).coerceIn(safeStart, text.length)
        if (cursor < safeStart) append(text.substring(cursor, safeStart))
        withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.ExtraBold)) {
            append(text.substring(safeStart, safeEnd))
        }
        cursor = safeEnd
    }
    if (cursor < text.length) append(text.substring(cursor))
}
