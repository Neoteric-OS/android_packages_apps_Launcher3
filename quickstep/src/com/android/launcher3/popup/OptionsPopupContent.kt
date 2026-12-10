/*
 * Copyright (C) 2026 Project 404
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.popup

import android.graphics.Rect
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import com.android.launcher3.popup.ui.PopupMenuItemDimens.popupMenuItemHeight
import com.android.launcher3.popup.ui.PopupMenuItemDimens.popupMenuItemHorizontalPadding
import com.android.launcher3.popup.ui.PopupMenuItemDimens.popupMenuItemIconSpacerWidth
import com.android.launcher3.popup.ui.PopupMenuItemDimens.popupMenuItemWidth
import com.android.launcher3.popup.ui.PopupMenuItemDimens.systemShortcutIconPadding
import com.android.launcher3.popup.ui.PopupMenuStyles

/**
 * The content of [OptionsPopupDialog], laid out as a column of cards with the recent wallpapers on
 * top of "Wallpaper & style", followed by the other options.
 *
 * @param wallpaperItem The "Wallpaper & style" option, if there is one.
 * @param otherItems The other options, in order.
 * @param wallpapers The recent wallpapers, the current one first. The carousel shows when there is
 *   more than one.
 * @param selectedWallpaperId The wallpaper checked in the carousel.
 * @param isApplying Whether a wallpaper is being set, which disables the carousel.
 * @param panelColor The background color of the cards.
 * @param maxHeight The tallest the menu can be; it scrolls past that.
 * @param onItemClick Called with a tapped option.
 * @param onWallpaperClick Called with a tapped wallpaper other than the selected one, and its
 *   bounds in the window.
 */
@Composable
fun OptionsPopupContent(
    wallpaperItem: PopupData?,
    otherItems: List<PopupData>,
    wallpapers: List<RecentWallpapers.Item>,
    selectedWallpaperId: MutableState<String?>,
    isApplying: MutableState<Boolean>,
    panelColor: Color,
    maxHeight: Dp,
    onItemClick: (PopupData) -> Unit,
    onWallpaperClick: (RecentWallpapers.Item, Rect) -> Unit,
) {
    val hasRecentWallpapers = wallpaperItem != null && wallpapers.size > 1
    val menuWidth = if (hasRecentWallpapers) OptionsPopupDimens.width else popupMenuItemWidth
    val cardCount = otherItems.size + if (wallpaperItem != null) 1 else 0
    fun positionOf(index: Int) =
        when {
            cardCount == 1 -> ItemPosition.ALL
            index == 0 -> ItemPosition.TOP
            index == cardCount - 1 -> ItemPosition.BOTTOM
            else -> ItemPosition.MIDDLE
        }
    Column(
        modifier =
            Modifier.widthIn(max = menuWidth)
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(vertical = OptionsPopupDimens.contentSpacerHeight),
        verticalArrangement = Arrangement.spacedBy(OptionsPopupDimens.contentSpacerHeight),
    ) {
        var index = 0
        if (wallpaperItem != null) {
            OptionsItemContainer(positionOf(index++), panelColor) {
                Column {
                    if (hasRecentWallpapers) {
                        WallpaperCarousel(
                            wallpapers,
                            selectedWallpaperId,
                            isApplying.value,
                            onWallpaperClick,
                        )
                    }
                    OptionsMenuItem(wallpaperItem, onItemClick)
                }
            }
        }
        otherItems.forEach {
            OptionsItemContainer(positionOf(index++), panelColor) {
                OptionsMenuItem(it, onItemClick)
            }
        }
    }
}

/** Where a card is in the menu, which decides which of its corners are rounded. */
enum class ItemPosition {
    TOP,
    MIDDLE,
    BOTTOM,
    ALL,
}

/** A card of the menu. */
@Composable
private fun OptionsItemContainer(
    position: ItemPosition,
    panelColor: Color,
    content: @Composable () -> Unit,
) {
    val topRadius =
        if (position == ItemPosition.TOP || position == ItemPosition.ALL) {
            OptionsPopupDimens.cornerRadius
        } else {
            OptionsPopupDimens.innerCornerRadius
        }
    val bottomRadius =
        if (position == ItemPosition.BOTTOM || position == ItemPosition.ALL) {
            OptionsPopupDimens.cornerRadius
        } else {
            OptionsPopupDimens.innerCornerRadius
        }
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .clip(
                    RoundedCornerShape(
                        topStart = topRadius,
                        topEnd = topRadius,
                        bottomStart = bottomRadius,
                        bottomEnd = bottomRadius,
                    )
                )
                .background(panelColor)
    ) {
        content()
    }
}

/** An option, as PopupMenuItem shows them in the popup menu. */
@Composable
private fun OptionsMenuItem(item: PopupData, onClick: (PopupData) -> Unit) {
    val title = stringResource(item.labelResId)
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    Surface(
        modifier = Modifier.fillMaxWidth().height(popupMenuItemHeight),
        shape = RoundedCornerShape(OptionsPopupDimens.itemCornerRadius),
        color =
            if (!isHovered) Color.Transparent
            else colorResource(R.color.materialColorSurfaceVariant),
        border =
            if (isFocused) BorderStroke(3.dp, colorResource(R.color.materialColorSecondary))
            else null,
    ) {
        Row(
            modifier =
                Modifier.fillMaxSize()
                    .hoverable(interactionSource)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                    ) {
                        onClick(item)
                    }
                    .padding(horizontal = popupMenuItemHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(modifier = Modifier.width(systemShortcutIconPadding))
            Box(
                modifier = Modifier.size(OptionsPopupDimens.itemIconSize),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(item.iconResId),
                    contentDescription = null,
                    modifier = Modifier.size(OptionsPopupDimens.itemIconSize),
                    tint = colorResource(R.color.materialColorOnSurface),
                )
            }
            Spacer(modifier = Modifier.width(popupMenuItemIconSpacerWidth))
            Text(
                text = title,
                color = colorResource(R.color.materialColorOnSurface),
                style = PopupMenuStyles.popupMenuItemTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The recent wallpapers; the selected one is wider and checked. */
@Composable
private fun WallpaperCarousel(
    wallpapers: List<RecentWallpapers.Item>,
    selectedId: MutableState<String?>,
    isApplying: Boolean,
    onClick: (RecentWallpapers.Item, Rect) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    top = OptionsPopupDimens.carouselTopPadding,
                    bottom = OptionsPopupDimens.carouselBottomPadding,
                )
                .height(OptionsPopupDimens.carouselHeight)
                .padding(horizontal = OptionsPopupDimens.carouselHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(OptionsPopupDimens.carouselSpacing),
        verticalAlignment = Alignment.Top,
    ) {
        wallpapers.forEachIndexed { index, wallpaper ->
            val isSelected = wallpaper.id == selectedId.value
            val weight by
                animateFloatAsState(
                    if (isSelected) OptionsPopupDimens.SELECTED_WEIGHT else 1f,
                    label = "WallpaperTileWeight",
                )
            var bounds by remember { mutableStateOf(Rect()) }
            WallpaperTile(
                wallpaper = wallpaper,
                description =
                    wallpaper.title
                        ?: stringResource(
                            R.string.recent_wallpaper_content_description,
                            index + 1,
                            wallpapers.size,
                        ),
                isSelected = isSelected,
                isApplying = isSelected && isApplying,
                enabled = !isApplying,
                onClick = {
                    if (!isSelected) {
                        selectedId.value = wallpaper.id
                        onClick(wallpaper, bounds)
                    }
                },
                modifier =
                    Modifier.weight(weight).fillMaxSize().onGloballyPositioned {
                        val r = it.boundsInWindow()
                        bounds =
                            Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                    },
            )
        }
    }
}

@Composable
private fun WallpaperTile(
    wallpaper: RecentWallpapers.Item,
    description: String,
    isSelected: Boolean,
    isApplying: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val cornerRadius by
        animateDpAsState(OptionsPopupDimens.tileCornerRadius, label = "WallpaperTileCorners")
    Box(
        modifier =
            modifier
                .semantics { selected = isSelected }
                .clip(RoundedCornerShape(cornerRadius))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .background(Color(wallpaper.placeholderColor)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = remember(wallpaper) { wallpaper.thumbnail.asImageBitmap() },
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (isSelected) {
            Box(
                modifier =
                    Modifier.size(OptionsPopupDimens.checkBackgroundSize)
                        .background(colorResource(android.R.color.system_accent1_300), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (isApplying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(OptionsPopupDimens.progressSize),
                        color = colorResource(android.R.color.system_accent1_900),
                        strokeWidth = OptionsPopupDimens.progressStrokeWidth,
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_wallpaper_selected),
                        contentDescription = null,
                        modifier = Modifier.size(OptionsPopupDimens.checkSize),
                        tint = colorResource(android.R.color.system_accent1_900),
                    )
                }
            }
        }
    }
}

/** Sizes of Pixel Launcher's options popup. */
object OptionsPopupDimens {
    val width = 348.dp
    val cornerRadius = 32.dp
    val innerCornerRadius = 4.dp
    val contentSpacerHeight = 2.dp
    val itemCornerRadius = 24.dp
    val itemIconSize = 24.dp
    val carouselHeight = 120.dp
    val carouselTopPadding = 16.dp
    val carouselBottomPadding = 8.dp
    val carouselHorizontalPadding = 16.dp
    val carouselSpacing = 8.dp
    val tileCornerRadius = 26.dp
    val checkBackgroundSize = 42.dp
    val checkSize = 20.dp
    val progressSize = 24.dp
    val progressStrokeWidth = 2.dp
    /** Size of the area around a touch that the menu opens next to. */
    val anchorSize = 32.dp
    /** Space kept free above and below the menu. */
    val screenMargin = 40.dp
    const val SELECTED_WEIGHT = 2.4f
}
