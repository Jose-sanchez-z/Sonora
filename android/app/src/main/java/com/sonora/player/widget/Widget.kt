package com.sonora.player.widget

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.*
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.*
import androidx.glance.layout.*
import androidx.glance.text.*
import androidx.glance.unit.ColorProvider
import androidx.media3.session.*
import com.sonora.player.*
import com.sonora.player.player.*
import com.sonora.player.util.art
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class SonoraReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = MusicWidget()
}

fun Sonora.refreshWidget() {
    scope.launch { MusicWidget().updateAll(this@refreshWidget) }
}

private val command = ActionParameters.Key<Int>("command")

class Transport : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val future =
            withContext(Dispatchers.Main) {
                MediaController.Builder(
                        context,
                        SessionToken(context, ComponentName(context, PlaybackService::class.java)),
                    )
                    .buildAsync()
            }
        try {
            withContext(Dispatchers.IO) { future.get(8, TimeUnit.SECONDS) }
            val app = context.applicationContext as Sonora
            val service = withTimeoutOrNull(5000) { app.playback.filterNotNull().first() } ?: return
            withContext(Dispatchers.Main) {
                when (val action = parameters[command] ?: 0) {
                    0 -> service.toggle()
                    2 ->
                        service.state.value.current?.song?.let { id ->
                            app.change(id) { it.copy(favorite = !it.favorite) }
                        }
                    else -> service.skip(action)
                }
            }
            delay(300)
            MusicWidget().updateAll(context)
        } finally {
            withContext(Dispatchers.Main) { MediaController.releaseFuture(future) }
        }
    }
}

class MusicWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as Sonora
        val state = app.playback.value?.state?.value ?: app.db.snapshot()?.let(::decode)
        val song = state?.current?.song?.let { app.db.song(it) }
        val favorite = song?.let { app.db.person(it.id)?.favorite } == true
        val bitmap =
            song
                ?.let { app.art(it) }
                ?.let { BitmapFactory.decodeFile(it.path) }
                ?.let { Bitmap.createScaledBitmap(it, 144, 144, true) }
        provideContent {
            val wide = LocalSize.current.width >= 220.dp
            val large = LocalSize.current.height >= 100.dp
            Column(
                GlanceModifier.fillMaxSize().background(Color(0xFF16191D)).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (wide || large)
                    Row(
                        GlanceModifier.fillMaxWidth()
                            .clickable(actionStartActivity<MainActivity>()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (bitmap != null)
                            Image(ImageProvider(bitmap), "Carátula", GlanceModifier.size(40.dp))
                        Column(GlanceModifier.defaultWeight().padding(horizontal = 6.dp)) {
                            Text(
                                (if (!large && song != null)
                                    (if (state?.playing == true) "▶ " else "Ⅱ ")
                                else "") + (song?.title ?: "Sonora"),
                                style =
                                    TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp),
                                maxLines = 1,
                            )
                            if (large)
                                Text(
                                    (if (state?.playing == true) "Sonando · " else "En pausa · ") +
                                        song?.artist.orEmpty(),
                                    style = TextStyle(color = ColorProvider(Color.LightGray)),
                                    maxLines = 1,
                                )
                        }
                    }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    for ((action, label) in
                        listOf(
                            -1 to "◀",
                            0 to if (state?.playing == true) "Ⅱ" else "▶",
                            1 to "▶▏",
                            2 to if (favorite) "♥" else "♡",
                        )) {
                        if (action != 2 || wide)
                            Text(
                                label,
                                GlanceModifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    .clickable(
                                        actionRunCallback<Transport>(
                                            actionParametersOf(command to action)
                                        )
                                    ),
                                style =
                                    TextStyle(
                                        color = ColorProvider(Color(0xFF63E791)),
                                        fontSize = 19.sp,
                                    ),
                            )
                    }
                }
            }
        }
    }
}
