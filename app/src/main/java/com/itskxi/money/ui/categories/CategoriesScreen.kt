package com.itskxi.money.ui.categories

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.itskxi.money.R
import com.itskxi.money.domain.CategoryKind
import com.itskxi.money.ui.icons.MoneyIcons
import com.itskxi.money.ui.theme.MoneyMotion
import com.itskxi.money.ui.theme.MoneyRadius
import com.itskxi.money.ui.theme.MoneyTheme

private val HeaderMinHeight = 52.dp
private val HeaderButtonSize = 48.dp
private val HeaderIconSize = 20.dp
private val DetailHeaderBadgeSize = 30.dp
private val DetailHeaderIconSize = 16.dp
private val SegmentMinHeight = 40.dp
private val TopCategoryRowHeight = 56.dp
private val SubcategoryRowHeight = 52.dp
private val CategoryIconCircleSize = 34.dp
private val CategoryIconSize = 18.dp
private val DragHandleWidth = 48.dp
private val DragBarWidth = 16.dp
private val DragBarHeight = 1.75.dp
private val DragBarSpacing = 3.5.dp
private val ArchivedSectionHeaderMinHeight = 40.dp
private val RestoreButtonMinHeight = 40.dp
private val ArchivedBannerMinHeight = 44.dp

private sealed interface ActiveCategorySheet {
    data object NewCategory : ActiveCategorySheet
    data class NewSubcategory(val parentId: String, val parentIconKey: String) : ActiveCategorySheet
    data class EditCategory(val categoryId: String) : ActiveCategorySheet
    data class EditSubcategory(val parentId: String, val subcategoryId: String) : ActiveCategorySheet
}

/**
 * The Categories management screen: switches smoothly between the top-level category list
 * (with Spending/Income tabs, drag-to-reorder and collapsible archived items) and a single
 * category's subcategory view, and hosts the add/edit bottom sheet. Stateless with respect to
 * persistence; see [CategoriesRoute].
 *
 * @param state current kind, active and archived categories, and the opened category if any.
 * @param actions callbacks wired to [CategoriesViewModel] and back navigation.
 */
@Composable
fun CategoriesScreen(
    state: CategoriesUiState,
    actions: CategoriesActions,
    modifier: Modifier = Modifier,
) {
    var activeSheet by remember { mutableStateOf<ActiveCategorySheet?>(null) }

    // Keep recently opened categories cached so the exiting detail screen does not go blank
    // while animating back to the list after state.selected becomes null.
    val cachedCategories = remember { HashMap<String, CategoryItemUi>() }
    state.selected?.let { cachedCategories[it.id] = it }

    AnimatedContent(
        targetState = state.selected?.id,
        transitionSpec = {
            val enteringCategory = targetState != null && initialState == null
            val leavingCategory = targetState == null && initialState != null
            val duration = MoneyMotion.FAST_MILLIS
            val easing = MoneyMotion.Standard
            when {
                enteringCategory -> (
                    fadeIn(tween(duration, easing = easing)) +
                        slideInHorizontally(tween(duration, easing = easing)) { it / 4 }
                    ).togetherWith(
                    fadeOut(tween(duration, easing = easing)) +
                        slideOutHorizontally(tween(duration, easing = easing)) { -it / 6 },
                )
                leavingCategory -> (
                    fadeIn(tween(duration, easing = easing)) +
                        slideInHorizontally(tween(duration, easing = easing)) { -it / 6 }
                    ).togetherWith(
                    fadeOut(tween(duration, easing = easing)) +
                        slideOutHorizontally(tween(duration, easing = easing)) { it / 4 },
                )
                else -> fadeIn(tween(duration, easing = easing))
                    .togetherWith(fadeOut(tween(duration, easing = easing)))
            }
        },
        label = "categories_screen_transition",
        modifier = modifier.fillMaxSize(),
    ) { categoryId ->
        if (categoryId == null) {
            CategoryListPane(
                state = state,
                onBack = actions.onBack,
                onSetKind = actions.onSetKind,
                onOpen = actions.onOpen,
                onAddCategory = { activeSheet = ActiveCategorySheet.NewCategory },
                onRestore = { id -> actions.onSetArchived(id, false) },
                onReorder = actions.onReorder,
            )
        } else {
            val category = state.selected?.takeIf { it.id == categoryId }
                ?: state.active.firstOrNull { it.id == categoryId }
                ?: state.archived.firstOrNull { it.id == categoryId }
                ?: cachedCategories[categoryId]
            if (category != null) {
                CategoryDetailPane(
                    category = category,
                    onBack = actions.onBack,
                    onEditCategory = { activeSheet = ActiveCategorySheet.EditCategory(category.id) },
                    onAddSubcategory = {
                        activeSheet = ActiveCategorySheet.NewSubcategory(
                            parentId = category.id,
                            parentIconKey = category.iconKey,
                        )
                    },
                    onEditSubcategory = { sub ->
                        activeSheet = ActiveCategorySheet.EditSubcategory(
                            parentId = category.id,
                            subcategoryId = sub.id,
                        )
                    },
                    onRestore = { id -> actions.onSetArchived(id, false) },
                    onReorder = actions.onReorder,
                )
            }
        }
    }

    when (val sheet = activeSheet) {
        ActiveCategorySheet.NewCategory -> {
            CategoryEditSheet(
                editing = null,
                isSubcategory = false,
                onSave = { name, iconKey -> actions.onAdd(null, name, iconKey) },
                onArchive = {},
                onDismiss = { activeSheet = null },
            )
        }
        is ActiveCategorySheet.NewSubcategory -> {
            CategoryEditSheet(
                editing = null,
                isSubcategory = true,
                onSave = { name, _ -> actions.onAdd(sheet.parentId, name, sheet.parentIconKey) },
                onArchive = {},
                onDismiss = { activeSheet = null },
            )
        }
        is ActiveCategorySheet.EditCategory -> {
            val category = state.selected?.takeIf { it.id == sheet.categoryId }
                ?: state.active.firstOrNull { it.id == sheet.categoryId }
                ?: state.archived.firstOrNull { it.id == sheet.categoryId }
            if (category != null) {
                CategoryEditSheet(
                    editing = category,
                    isSubcategory = false,
                    onSave = { name, iconKey -> actions.onUpdate(category.id, name, iconKey) },
                    onArchive = {
                        actions.onSetArchived(category.id, true)
                        if (state.selected?.id == category.id) actions.onBack()
                    },
                    onDismiss = { activeSheet = null },
                )
            }
        }
        is ActiveCategorySheet.EditSubcategory -> {
            val parent = state.selected?.takeIf { it.id == sheet.parentId }
                ?: state.active.firstOrNull { it.id == sheet.parentId }
                ?: state.archived.firstOrNull { it.id == sheet.parentId }
            val sub = parent?.children?.firstOrNull { it.id == sheet.subcategoryId }
                ?: parent?.archivedChildren?.firstOrNull { it.id == sheet.subcategoryId }
            if (sub != null) {
                CategoryEditSheet(
                    editing = sub,
                    isSubcategory = true,
                    onSave = { name, _ -> actions.onUpdate(sub.id, name, sub.iconKey) },
                    onArchive = { actions.onSetArchived(sub.id, true) },
                    onDismiss = { activeSheet = null },
                    mergeChoices = if (sub.archived) emptyList() else parent?.children.orEmpty().filter { it.id != sub.id },
                    onMerge = { into -> actions.onMerge(sub.id, into) },
                )
            }
        }
        null -> Unit
    }
}

@Composable
private fun CategoryListPane(
    state: CategoriesUiState,
    onBack: () -> Unit,
    onSetKind: (CategoryKind) -> Unit,
    onOpen: (String) -> Unit,
    onAddCategory: () -> Unit,
    onRestore: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val colors = MoneyTheme.colors
    var archivedExpanded by rememberSaveable(state.kind) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        CategoryListHeader(
            onBack = onBack,
            onAddCategory = onAddCategory,
        )

        if (state.loading) {
            Spacer(Modifier.weight(1f))
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                KindSegmentedSwitch(
                    selected = state.kind,
                    onSelect = onSetKind,
                )

                if (state.active.isNotEmpty()) {
                    val lastActiveId = state.active.last().id
                    CategoryCard {
                        ReorderColumn(
                            items = state.active,
                            itemId = { it.id },
                            rowHeight = TopCategoryRowHeight,
                            onReorder = onReorder,
                            moveUpLabel = stringResource(R.string.categories_move_up),
                            moveDownLabel = stringResource(R.string.categories_move_down),
                        ) { item, handle, dragged ->
                            TopCategoryRow(
                                item = item,
                                handle = handle,
                                dragged = dragged,
                                showDivider = !dragged && item.id != lastActiveId,
                                onClick = { onOpen(item.id) },
                            )
                        }
                    }
                }

                if (state.archived.isNotEmpty()) {
                    ArchivedSection(
                        items = state.archived,
                        showIcons = true,
                        expanded = archivedExpanded,
                        onToggle = { archivedExpanded = !archivedExpanded },
                        onClickItem = { onOpen(it.id) },
                        onRestore = { onRestore(it.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryDetailPane(
    category: CategoryItemUi,
    onBack: () -> Unit,
    onEditCategory: () -> Unit,
    onAddSubcategory: () -> Unit,
    onEditSubcategory: (CategoryItemUi) -> Unit,
    onRestore: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val colors = MoneyTheme.colors
    var archivedExpanded by rememberSaveable(category.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgCanvas),
    ) {
        CategoryDetailHeader(
            category = category,
            onBack = onBack,
            onEditCategory = onEditCategory,
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (category.archived) {
                ArchivedCategoryBanner(
                    onRestore = { onRestore(category.id) },
                )
            }

            CategoryCard {
                if (category.children.isNotEmpty()) {
                    ReorderColumn(
                        items = category.children,
                        itemId = { it.id },
                        rowHeight = SubcategoryRowHeight,
                        onReorder = onReorder,
                        moveUpLabel = stringResource(R.string.categories_move_up),
                        moveDownLabel = stringResource(R.string.categories_move_down),
                    ) { child, handle, dragged ->
                        SubcategoryRow(
                            item = child,
                            handle = handle,
                            dragged = dragged,
                            showDivider = !dragged,
                            onClick = { onEditSubcategory(child) },
                        )
                    }
                }

                AddSubcategoryRow(onClick = onAddSubcategory)
            }

            if (category.archivedChildren.isNotEmpty()) {
                ArchivedSection(
                    items = category.archivedChildren,
                    showIcons = false,
                    expanded = archivedExpanded,
                    onToggle = { archivedExpanded = !archivedExpanded },
                    onClickItem = onEditSubcategory,
                    onRestore = { onRestore(it.id) },
                )
            }
        }
    }
}

@Composable
private fun CategoryListHeader(
    onBack: () -> Unit,
    onAddCategory: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgSurface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HeaderMinHeight)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.categories_back_cd),
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
            Text(
                text = stringResource(R.string.categories_title),
                style = MoneyTheme.type.pageTitle,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onAddCategory,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.Plus,
                    contentDescription = stringResource(R.string.categories_add_cd),
                    tint = colors.accentInk,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun CategoryDetailHeader(
    category: CategoryItemUi,
    onBack: () -> Unit,
    onEditCategory: () -> Unit,
) {
    val colors = MoneyTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bgSurface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HeaderMinHeight)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.categories_back_cd),
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(DetailHeaderBadgeSize)
                        .clip(CircleShape)
                        .background(if (category.archived) colors.bgSubtle else colors.bgAccentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MoneyIcons.byKey(category.iconKey),
                        contentDescription = null,
                        tint = if (category.archived) colors.inkMuted else colors.accentInk,
                        modifier = Modifier.size(DetailHeaderIconSize),
                    )
                }
                Text(
                    text = category.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.015).em,
                    lineHeight = 22.sp,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onEditCategory,
                modifier = Modifier.size(HeaderButtonSize),
            ) {
                Icon(
                    imageVector = MoneyIcons.Edit,
                    contentDescription = stringResource(R.string.categories_edit_cd),
                    tint = colors.inkSecondary,
                    modifier = Modifier.size(HeaderIconSize),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderHairline)
    }
}

@Composable
private fun KindSegmentedSwitch(
    selected: CategoryKind,
    onSelect: (CategoryKind) -> Unit,
) {
    val colors = MoneyTheme.colors
    val containerShape = RoundedCornerShape(MoneyRadius.Tile)
    val pillShape = RoundedCornerShape(10.dp)
    val options = listOf(
        CategoryKind.EXPENSE to R.string.categories_kind_spending,
        CategoryKind.INCOME to R.string.categories_kind_income,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(containerShape)
            .background(colors.bgSubtle)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (kind, labelRes) ->
            val active = kind == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = SegmentMinHeight)
                    .then(
                        if (active) {
                            Modifier.shadow(
                                elevation = 1.dp,
                                shape = pillShape,
                                ambientColor = colors.shade.copy(alpha = 0.08f),
                                spotColor = colors.shade.copy(alpha = 0.08f),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(pillShape)
                    .background(if (active) colors.bgSurface else colors.bgSubtle)
                    .semantics { this.selected = active }
                    .clickable(role = Role.Tab) { onSelect(kind) }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(labelRes),
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) colors.accentInk else colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CategoryCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Card)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 1.dp,
                shape = shape,
                ambientColor = colors.shade.copy(alpha = 0.05f),
                spotColor = colors.shade.copy(alpha = 0.05f),
            )
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderHairline, shape),
        content = content,
    )
}

@Composable
private fun TopCategoryRow(
    item: CategoryItemUi,
    handle: Modifier,
    dragged: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val dragShape = RoundedCornerShape(MoneyRadius.Tile)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (dragged) {
                    Modifier
                        .shadow(
                            elevation = 6.dp,
                            shape = dragShape,
                            ambientColor = colors.shade.copy(alpha = 0.14f),
                            spotColor = colors.shade.copy(alpha = 0.14f),
                        )
                        .clip(dragShape)
                        .background(colors.bgSurface)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(start = 14.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(CategoryIconCircleSize)
                        .clip(CircleShape)
                        .background(colors.bgAccentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MoneyIcons.byKey(item.iconKey),
                        contentDescription = null,
                        tint = colors.accentInk,
                        modifier = Modifier.size(CategoryIconSize),
                    )
                }
                Text(
                    text = item.name,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.children.isNotEmpty()) {
                    Text(
                        text = item.children.size.toString(),
                        style = MoneyTheme.type.rowMeta.copy(fontSize = 12.5.sp, lineHeight = 16.sp),
                        color = colors.inkMuted,
                        maxLines = 1,
                    )
                }
            }
            DragHandle(handle = handle)
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp),
                thickness = 1.dp,
                color = colors.borderHairline,
            )
        }
    }
}

@Composable
private fun SubcategoryRow(
    item: CategoryItemUi,
    handle: Modifier,
    dragged: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val dragShape = RoundedCornerShape(MoneyRadius.Tile)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (dragged) {
                    Modifier
                        .shadow(
                            elevation = 6.dp,
                            shape = dragShape,
                            ambientColor = colors.shade.copy(alpha = 0.14f),
                            spotColor = colors.shade.copy(alpha = 0.14f),
                        )
                        .clip(dragShape)
                        .background(colors.bgSurface)
                } else {
                    Modifier
                },
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(start = 16.dp, end = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = item.name,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DragHandle(handle = handle)
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp),
                thickness = 1.dp,
                color = colors.borderHairline,
            )
        }
    }
}

@Composable
private fun AddSubcategoryRow(onClick: () -> Unit) {
    val colors = MoneyTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SubcategoryRowHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = MoneyIcons.Plus,
            contentDescription = null,
            tint = colors.accentInk,
            modifier = Modifier.size(CategoryIconSize),
        )
        Text(
            text = stringResource(R.string.categories_add_sub),
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.accentInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The three bars a row is dragged by. */
@Composable
internal fun DragHandle(handle: Modifier) {
    val colors = MoneyTheme.colors
    val dragDescription = stringResource(R.string.categories_drag_cd)
    Box(
        modifier = Modifier
            .width(DragHandleWidth)
            .fillMaxHeight()
            .then(handle)
            .semantics { contentDescription = dragDescription },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(DragBarSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .width(DragBarWidth)
                        .height(DragBarHeight)
                        .clip(CircleShape)
                        .background(colors.inkMuted),
                )
            }
        }
    }
}

@Composable
private fun ArchivedCategoryBanner(onRestore: () -> Unit) {
    val colors = MoneyTheme.colors
    val shape = RoundedCornerShape(MoneyRadius.Tile)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = ArchivedBannerMinHeight)
            .clip(shape)
            .background(colors.bgSubtle)
            .border(1.dp, colors.borderHairline, shape)
            .padding(start = 14.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.categories_archived_banner),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onRestore,
            modifier = Modifier.defaultMinSize(minHeight = RestoreButtonMinHeight),
        ) {
            Text(
                text = stringResource(R.string.categories_restore),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentInk,
            )
        }
    }
}

@Composable
private fun ArchivedSection(
    items: List<CategoryItemUi>,
    showIcons: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onClickItem: (CategoryItemUi) -> Unit,
    onRestore: (CategoryItemUi) -> Unit,
) {
    val colors = MoneyTheme.colors
    val toggleLabel = stringResource(
        if (expanded) R.string.categories_archived_collapse_cd else R.string.categories_archived_expand_cd,
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = ArchivedSectionHeaderMinHeight)
                .clip(RoundedCornerShape(MoneyRadius.Tile))
                .clickable(
                    role = Role.Button,
                    onClickLabel = toggleLabel,
                    onClick = onToggle,
                )
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.categories_archived_header, items.size),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.inkMuted,
                maxLines = 1,
            )
            Icon(
                imageVector = if (expanded) MoneyIcons.ChevronUp else MoneyIcons.ChevronDown,
                contentDescription = null,
                tint = colors.inkMuted,
                modifier = Modifier.size(18.dp),
            )
        }

        if (expanded) {
            CategoryCard {
                items.forEachIndexed { index, item ->
                    ArchivedCategoryRow(
                        item = item,
                        showIcon = showIcons,
                        onClick = { onClickItem(item) },
                        onRestore = { onRestore(item) },
                    )
                    if (index < items.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 1.dp,
                            color = colors.borderHairline,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchivedCategoryRow(
    item: CategoryItemUi,
    showIcon: Boolean,
    onClick: () -> Unit,
    onRestore: () -> Unit,
) {
    val colors = MoneyTheme.colors
    val rowHeight = if (showIcon) TopCategoryRowHeight else SubcategoryRowHeight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = rowHeight)
            .padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = rowHeight)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = if (showIcon) 14.dp else 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (showIcon) {
                Box(
                    modifier = Modifier
                        .size(CategoryIconCircleSize)
                        .clip(CircleShape)
                        .background(colors.bgSubtle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = MoneyIcons.byKey(item.iconKey),
                        contentDescription = null,
                        tint = colors.inkMuted,
                        modifier = Modifier.size(CategoryIconSize),
                    )
                }
            }
            Text(
                text = item.name,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = onRestore,
            modifier = Modifier.defaultMinSize(minHeight = RestoreButtonMinHeight),
        ) {
            Text(
                text = stringResource(R.string.categories_restore),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentInk,
            )
        }
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun CategoriesListPreview() {
    val food = CategoryItemUi(
        id = "expense.food",
        name = "Food & Drinks",
        iconKey = "food",
        children = listOf(
            CategoryItemUi("expense.food.meals", "Meals", "food"),
            CategoryItemUi("expense.food.drinks", "Drinks", "food"),
            CategoryItemUi("expense.food.snacks", "Snacks & Desserts", "food"),
            CategoryItemUi("expense.food.groceries", "Groceries", "food"),
            CategoryItemUi("expense.food.delivery", "Delivery", "food"),
        ),
    )
    MoneyTheme {
        CategoriesScreen(
            state = CategoriesUiState(
                loading = false,
                kind = CategoryKind.EXPENSE,
                active = listOf(
                    food,
                    CategoryItemUi(
                        id = "expense.transport",
                        name = "Transport",
                        iconKey = "transport",
                        children = listOf(
                            CategoryItemUi("expense.transport.fuel", "Fuel", "transport"),
                            CategoryItemUi("expense.transport.parking", "Parking", "transport"),
                            CategoryItemUi("expense.transport.toll", "Toll", "transport"),
                        ),
                    ),
                    CategoryItemUi(
                        id = "expense.home",
                        name = "Home",
                        iconKey = "home",
                        children = listOf(
                            CategoryItemUi("expense.home.rent", "Rent", "home"),
                            CategoryItemUi("expense.home.utilities", "Water & Electricity", "home"),
                        ),
                    ),
                    CategoryItemUi(id = "expense.other", name = "Other", iconKey = "other"),
                ),
                archived = listOf(
                    CategoryItemUi(id = "expense.hobby", name = "Hobbies", iconKey = "camera", archived = true),
                    CategoryItemUi(id = "expense.pets", name = "Pets", iconKey = "tag", archived = true),
                ),
            ),
            actions = CategoriesActions(),
        )
    }
}

@Preview(widthDp = 384, heightDp = 832, showBackground = true)
@Composable
private fun CategoriesDetailPreview() {
    val food = CategoryItemUi(
        id = "expense.food",
        name = "Food & Drinks",
        iconKey = "food",
        children = listOf(
            CategoryItemUi("expense.food.meals", "Meals", "food"),
            CategoryItemUi("expense.food.drinks", "Drinks", "food"),
            CategoryItemUi("expense.food.snacks", "Snacks & Desserts", "food"),
            CategoryItemUi("expense.food.groceries", "Groceries", "food"),
            CategoryItemUi("expense.food.delivery", "Delivery", "food"),
        ),
        archivedChildren = listOf(
            CategoryItemUi("expense.food.catering", "Catering", "food", archived = true),
        ),
    )
    MoneyTheme {
        CategoriesScreen(
            state = CategoriesUiState(
                loading = false,
                kind = CategoryKind.EXPENSE,
                active = listOf(food),
                selected = food,
            ),
            actions = CategoriesActions(),
        )
    }
}
