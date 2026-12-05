package dev.frost819.newbv.app.ui.component.livecard

import dev.frost819.newbv.app.ui.component.glassFocusSource
import dev.frost819.newbv.app.ui.component.GLASS_FOCUS_SCALE
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import dev.frost819.newbv.app.ui.text.Text
import coil3.compose.AsyncImage
import dev.frost819.newbv.core.focus.touchClickable

/**
 * 直播卡片。
 *
 * 展示直播封面、分区名、人气数、标题、主播名。
 * 点击卡片进入直播间。
 *
 * @param data 卡片数据。
 * @param onClick 点击回调。
 */
@Composable
fun LiveRoomCard(
    modifier: Modifier = Modifier,
    data: LiveRoomCardData,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth()) {
        Card(
            onClick = onClick,
            modifier =
                Modifier
                    .glassFocusSource(focused)
                    .fillMaxWidth()
                    .aspectRatio(1.78f)
                    .touchClickable(onClick = onClick)
                    .onFocusChanged { focused = it.hasFocus },
            shape = CardDefaults.shape(MaterialTheme.shapes.large),
            scale = CardDefaults.scale(focusedScale = GLASS_FOCUS_SCALE),
            border = CardDefaults.border(border = Border.None, focusedBorder = Border.None, pressedBorder = Border.None),
        ) {
            LiveCardCover(
                cover = data.cover,
                areaName = data.areaV2Name,
                onlineString = data.onlineString,
            )
        }

        LiveCardInfo(
            modifier = Modifier.fillMaxWidth(),
            title = data.title,
            uname = data.uname,
        )
    }
}

@Composable
private fun LiveCardCover(
    modifier: Modifier = Modifier,
    cover: String,
    areaName: String,
    onlineString: String,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clip(MaterialTheme.shapes.large),
    ) {
        AsyncImage(
            modifier =
                Modifier
                    .fillMaxSize()
                    .clip(MaterialTheme.shapes.large),
            model = cover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
        )

        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.6f),
                                ),
                        ),
                    ),
        )

        if (areaName.isNotBlank()) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = areaName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                )
            }
        }

        Row(
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.error),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = onlineString,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LiveCardInfo(
    modifier: Modifier = Modifier,
    title: String,
    uname: String,
) {
    Column(
        modifier = modifier.padding(vertical = 6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = uname,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LiveRoomCardPreview() {
    dev.frost819.newbv.core.theme.BVTheme {
        Box(modifier = Modifier.width(380.dp)) {
            LiveRoomCard(
                data =
                    LiveRoomCardData(
                        roomId = 2537621,
                        title = "你控燈，我來拍。互動拍拍燈(砸地鼠玩法)",
                        uname = "諾艾爾",
                        uid = 33306582,
                        cover = "",
                        face = "",
                        areaV2Name = "搞笑整蠱",
                        areaV2ParentName = "互動玩法",
                        onlineString = "1.2萬",
                        watchedString = "3.5萬",
                    ),
                onClick = {},
            )
        }
    }
}
