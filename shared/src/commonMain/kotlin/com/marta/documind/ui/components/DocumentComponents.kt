package com.marta.documind.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import org.jetbrains.compose.ui.tooling.preview.Preview
import com.marta.documind.resources.Res
import com.marta.documind.resources.cd_back
import com.marta.documind.resources.cd_more_options
import com.marta.documind.resources.chat_sample_answer_body
import com.marta.documind.resources.chat_sample_answer_lead
import com.marta.documind.resources.citation_marker
import com.marta.documind.resources.citation_page_section
import com.marta.documind.resources.citation_view_passage
import com.marta.documind.resources.cover_label
import com.marta.documind.resources.detail_ready_to_chat
import com.marta.documind.resources.doc_annual_report
import com.marta.documind.resources.library_recent
import com.marta.documind.resources.library_sort_last_opened
import com.marta.documind.resources.meta_separator
import com.marta.documind.resources.page_title
import com.marta.documind.resources.pages_count
import com.marta.documind.resources.preview_continue_conversation
import com.marta.documind.resources.preview_cover_title
import com.marta.documind.resources.preview_opened_just_now
import com.marta.documind.resources.sources_count
import com.marta.documind.resources.tab_chat
import com.marta.documind.resources.tab_document
import com.marta.documind.resources.tab_lab
import com.marta.documind.ui.utils.formatFileSize
import org.jetbrains.compose.resources.pluralStringResource
import com.marta.documind.resources.ic_arrow_down
import com.marta.documind.resources.ic_arrow_left
import com.marta.documind.resources.ic_arrow_up_right
import com.marta.documind.resources.ic_chevron_right
import com.marta.documind.resources.ic_file_text
import com.marta.documind.resources.ic_flask_round
import com.marta.documind.resources.ic_message_circle
import com.marta.documind.resources.ic_more_vertical
import com.marta.documind.ui.theme.ChatbotTheme
import com.marta.documind.ui.theme.Dimens
import com.marta.documind.ui.theme.DocuMindTheme

/** White document header: back, title + subtitle, more options. Draws behind the status bar. */
@Composable
fun DocumentTopBar(
    title: String,
    subtitle: String,
    onBackClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .hairlineEdge(DmEdge.Bottom)
            .windowInsetsPadding(WindowInsets.statusBars)
            .heightIn(min = Dimens.topBarHeight)
            .padding(horizontal = Dimens.space8),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DmIconButton(
            icon = painterResource(Res.drawable.ic_arrow_left),
            contentDescription = stringResource(Res.string.cd_back),
            onClick = onBackClick,
        )
        Column(
            modifier = Modifier.weight(1f).padding(vertical = Dimens.space8),
            verticalArrangement = Arrangement.spacedBy(Dimens.space4),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DmIconButton(
            icon = painterResource(Res.drawable.ic_more_vertical),
            contentDescription = stringResource(Res.string.cd_more_options),
            onClick = onMoreClick,
        )
    }
}

/** One entry of [DocumentTabBar]. */
data class DocumentTabItem(val label: String, val icon: Painter)

/** Bottom tab bar of the document detail. Stateless: the caller owns the selection. */
@Composable
fun DocumentTabBar(
    tabs: List<DocumentTabItem>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .hairlineEdge(DmEdge.Top)
            .windowInsetsPadding(WindowInsets.navigationBars)
            // At least 72 dp, but grows with large fonts so every tab keeps the same height.
            .heightIn(min = Dimens.tabBarHeight)
            .height(IntrinsicSize.Min)
            .padding(horizontal = Dimens.space16, vertical = Dimens.space8)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space8),
    ) {
        tabs.forEachIndexed { index, tab ->
            DocumentTab(
                item = tab,
                selected = index == selectedIndex,
                onClick = { onTabSelected(index) },
            )
        }
    }
}

@Composable
private fun RowScope.DocumentTab(
    item: DocumentTabItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(shape)
            .background(if (selected) colors.background else colors.surface)
            .border(Dimens.hairline, colors.outline, shape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = Dimens.space12, vertical = Dimens.space8),
        verticalArrangement = Arrangement.spacedBy(Dimens.space6, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        DmIconTile(
            icon = item.icon,
            style = if (selected) DmIconTileStyle.Accent else DmIconTileStyle.Neutral,
            shape = DocuMindTheme.shapes.pill,
        )
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Decorative PDF thumbnail of a document card. */
@Composable
fun DocumentCover(
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val type = DocuMindTheme.typography
    // The cover is a decorative picture of a page (hidden from accessibility services),
    // so its tiny print keeps a fixed size instead of following the font size setting.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        Column(
            modifier = modifier
                .clearAndSetSemantics {}
                .size(width = Dimens.coverWidth, height = Dimens.coverHeight)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(colors.primaryContainer)
                .padding(Dimens.coverPadding),
            verticalArrangement = Arrangement.spacedBy(Dimens.coverGap),
        ) {
            Text(text = title, style = type.coverTitle, color = colors.primary, maxLines = 1, softWrap = false)
            Box(Modifier.size(width = Dimens.coverRuleLong, height = Dimens.coverRule).background(colors.primary))
            Box(Modifier.size(width = Dimens.coverRuleShort, height = Dimens.coverRule).background(colors.outline))
            Text(text = stringResource(Res.string.cover_label), style = type.coverLabel, color = colors.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
    }
}

/** Library card for a document: cover, title, metadata, optional activity and chevron. */
@Composable
fun DocumentListItem(
    title: String,
    coverTitle: String,
    metadata: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    activity: String? = null,
) {
    DmSurfaceCard(
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.documentCardMinHeight),
        contentPadding = PaddingValues(Dimens.space12),
        verticalArrangement = Arrangement.Center,
        onClick = onClick,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.space12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DocumentCover(title = coverTitle)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Dimens.space7),
            ) {
                Text(text = title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(text = metadata, style = DocuMindTheme.typography.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
                activity?.let {
                    Text(text = it, style = DocuMindTheme.typography.meta, color = DocuMindTheme.colors.success)
                }
            }
            Icon(
                painter = painterResource(Res.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Dimens.iconL),
            )
        }
    }
}

/** Card linking an answer to the page of the document it cites. */
@Composable
fun CitationCard(
    citationNumber: Int,
    documentTitle: String,
    location: String,
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    DmSurfaceCard(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(Dimens.space14),
        verticalArrangement = Arrangement.spacedBy(Dimens.space10),
        onClick = onClick,
        onClickLabel = actionLabel,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(Res.drawable.ic_file_text), contentDescription = null, tint = accent, modifier = Modifier.size(Dimens.iconM))
            Spacer(Modifier.width(Dimens.space7))
            Text(
                text = stringResource(Res.string.citation_marker, citationNumber) + "  " + documentTitle,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(painterResource(Res.drawable.ic_arrow_up_right), contentDescription = null, tint = accent, modifier = Modifier.size(Dimens.iconL))
        }
        Text(text = location, style = DocuMindTheme.typography.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = actionLabel, style = MaterialTheme.typography.labelSmall, color = accent)
    }
}

/** Paragraph of an assistant answer: optional bold lead, body and a violet [n] citation marker. */
@Composable
fun CitedParagraph(
    body: String,
    modifier: Modifier = Modifier,
    lead: String? = null,
    citationNumber: Int? = null,
) {
    val emphasis = MaterialTheme.typography.titleSmall.fontWeight
    val accent = MaterialTheme.colorScheme.primary
    val marker = citationNumber?.let { stringResource(Res.string.citation_marker, it) }
    Text(
        text = buildAnnotatedString {
            lead?.let {
                withStyle(SpanStyle(fontWeight = emphasis)) { append(it) }
                append(" ")
            }
            append(body)
            marker?.let {
                append(" ")
                withStyle(SpanStyle(fontWeight = emphasis, color = accent)) { append(it) }
            }
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    )
}

/** List heading with an optional count and a trailing action. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    count: Int? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The action keeps its natural width; the title and count share the rest and wrap by words.
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
            )
            count?.let {
                Spacer(Modifier.width(Dimens.space10))
                Text(
                    text = it.toString(),
                    style = MaterialTheme.typography.bodyLarge.copy(lineHeight = MaterialTheme.typography.titleSmall.lineHeight),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        action?.invoke()
    }
}

/** Small muted text action with a trailing icon ("Last opened ↓"). */
@Composable
fun DmInlineAction(
    text: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .heightIn(min = Dimens.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = Dimens.space8),
        horizontalArrangement = Arrangement.spacedBy(Dimens.space4 + Dimens.hairline),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = DocuMindTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Dimens.iconS))
    }
}

private const val PREVIEW_SIZE_BYTES = 2_516_582L // 2.4 MB

@Preview
@Composable
private fun DocumentComponentsPreview() {
    ChatbotTheme {
        Column(
            modifier = Modifier.background(MaterialTheme.colorScheme.background),
            verticalArrangement = Arrangement.spacedBy(Dimens.space16),
        ) {
            val separator = stringResource(Res.string.meta_separator)
            val documentTitle = stringResource(Res.string.doc_annual_report)
            DocumentTopBar(
                title = documentTitle,
                subtitle = pluralStringResource(Res.plurals.pages_count, 24, 24) + separator +
                    stringResource(Res.string.detail_ready_to_chat),
                onBackClick = {},
                onMoreClick = {},
            )
            Column(
                modifier = Modifier.padding(horizontal = Dimens.space24),
                verticalArrangement = Arrangement.spacedBy(Dimens.space12),
            ) {
                SectionHeader(title = stringResource(Res.string.library_recent), count = 3) {
                    DmInlineAction(
                        text = stringResource(Res.string.library_sort_last_opened),
                        icon = painterResource(Res.drawable.ic_arrow_down),
                        onClick = {},
                    )
                }
                DocumentListItem(
                    title = documentTitle,
                    coverTitle = stringResource(Res.string.preview_cover_title),
                    metadata = listOf(
                        pluralStringResource(Res.plurals.sources_count, 24, 24),
                        formatFileSize(PREVIEW_SIZE_BYTES),
                        stringResource(Res.string.preview_opened_just_now),
                    ).joinToString(separator),
                    activity = stringResource(Res.string.preview_continue_conversation),
                    onClick = {},
                )
                CitedParagraph(
                    lead = stringResource(Res.string.chat_sample_answer_lead),
                    body = stringResource(Res.string.chat_sample_answer_body),
                    citationNumber = 1,
                )
                CitationCard(
                    citationNumber = 1,
                    documentTitle = documentTitle,
                    location = stringResource(Res.string.citation_page_section, 12, stringResource(Res.string.page_title)),
                    actionLabel = stringResource(Res.string.citation_view_passage),
                    onClick = {},
                )
            }
            DocumentTabBar(
                tabs = listOf(
                    DocumentTabItem(stringResource(Res.string.tab_chat), painterResource(Res.drawable.ic_message_circle)),
                    DocumentTabItem(stringResource(Res.string.tab_document), painterResource(Res.drawable.ic_file_text)),
                    DocumentTabItem(stringResource(Res.string.tab_lab), painterResource(Res.drawable.ic_flask_round)),
                ),
                selectedIndex = 0,
                onTabSelected = {},
            )
        }
    }
}
