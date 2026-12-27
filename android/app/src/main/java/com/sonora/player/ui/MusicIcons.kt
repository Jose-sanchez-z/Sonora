/*
 * Copyright 2025 The Android Open Source Project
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

// AndroidX material-icons-extended 1.7.8, selected glyphs relocated for Sonora.
package com.sonora.player.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.vector.ImageVector

public val Icons.Rounded.ArrowDownward: ImageVector
    get() {
        if (_arrowDownward != null) {
            return _arrowDownward!!
        }
        _arrowDownward =
            materialIcon(name = "Rounded.ArrowDownward") {
                materialPath {
                    moveTo(11.0f, 5.0f)
                    verticalLineToRelative(11.17f)
                    lineToRelative(-4.88f, -4.88f)
                    curveToRelative(-0.39f, -0.39f, -1.03f, -0.39f, -1.42f, 0.0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0.0f, 1.41f)
                    lineToRelative(6.59f, 6.59f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0.0f)
                    lineToRelative(6.59f, -6.59f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0.0f, -1.41f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0.0f)
                    lineTo(13.0f, 16.17f)
                    verticalLineTo(5.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    close()
                }
            }
        return _arrowDownward!!
    }

private var _arrowDownward: ImageVector? = null

public val Icons.Rounded.ArrowUpward: ImageVector
    get() {
        if (_arrowUpward != null) {
            return _arrowUpward!!
        }
        _arrowUpward =
            materialIcon(name = "Rounded.ArrowUpward") {
                materialPath {
                    moveTo(13.0f, 19.0f)
                    verticalLineTo(7.83f)
                    lineToRelative(4.88f, 4.88f)
                    curveToRelative(0.39f, 0.39f, 1.03f, 0.39f, 1.42f, 0.0f)
                    curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0.0f, -1.41f)
                    lineToRelative(-6.59f, -6.59f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0.0f)
                    lineToRelative(-6.6f, 6.58f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0.0f, 1.41f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0.0f)
                    lineTo(11.0f, 7.83f)
                    verticalLineTo(19.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    close()
                }
            }
        return _arrowUpward!!
    }

private var _arrowUpward: ImageVector? = null

public val Icons.Rounded.BarChart: ImageVector
    get() {
        if (_barChart != null) {
            return _barChart!!
        }
        _barChart =
            materialIcon(name = "Rounded.BarChart") {
                materialPath {
                    moveTo(6.0f, 20.0f)
                    lineTo(6.0f, 20.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-7.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(0.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(7.0f)
                    curveTo(4.0f, 19.1f, 4.9f, 20.0f, 6.0f, 20.0f)
                    close()
                }
                materialPath {
                    moveTo(16.0f, 15.0f)
                    verticalLineToRelative(3.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(0.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-3.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(0.0f)
                    curveTo(16.9f, 13.0f, 16.0f, 13.9f, 16.0f, 15.0f)
                    close()
                }
                materialPath {
                    moveTo(12.0f, 20.0f)
                    lineTo(12.0f, 20.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineTo(6.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(0.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(12.0f)
                    curveTo(10.0f, 19.1f, 10.9f, 20.0f, 12.0f, 20.0f)
                    close()
                }
            }
        return _barChart!!
    }

private var _barChart: ImageVector? = null

public val Icons.Rounded.DragHandle: ImageVector
    get() {
        if (_dragHandle != null) {
            return _dragHandle!!
        }
        _dragHandle =
            materialIcon(name = "Rounded.DragHandle") {
                materialPath {
                    moveTo(19.0f, 9.0f)
                    horizontalLineTo(5.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(0.45f, 1.0f, 1.0f, 1.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    close()
                    moveTo(5.0f, 15.0f)
                    horizontalLineToRelative(14.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineTo(5.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(0.45f, 1.0f, 1.0f, 1.0f)
                    close()
                }
            }
        return _dragHandle!!
    }

private var _dragHandle: ImageVector? = null

public val Icons.Rounded.GraphicEq: ImageVector
    get() {
        if (_graphicEq != null) {
            return _graphicEq!!
        }
        _graphicEq =
            materialIcon(name = "Rounded.GraphicEq") {
                materialPath {
                    moveTo(8.0f, 18.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(9.0f, 7.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    close()
                    moveTo(12.0f, 22.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(13.0f, 3.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(18.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    close()
                    moveTo(4.0f, 14.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    close()
                    moveTo(16.0f, 18.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(17.0f, 7.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    close()
                    moveTo(19.0f, 11.0f)
                    verticalLineToRelative(2.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-2.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    close()
                }
            }
        return _graphicEq!!
    }

private var _graphicEq: ImageVector? = null

public val Icons.Rounded.LibraryMusic: ImageVector
    get() {
        if (_libraryMusic != null) {
            return _libraryMusic!!
        }
        _libraryMusic =
            materialIcon(name = "Rounded.LibraryMusic") {
                materialPath {
                    moveTo(20.0f, 2.0f)
                    lineTo(8.0f, 2.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(12.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(12.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(22.0f, 4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    close()
                    moveTo(17.0f, 7.0f)
                    horizontalLineToRelative(-2.0f)
                    verticalLineToRelative(5.37f)
                    curveToRelative(0.0f, 1.27f, -0.9f, 2.44f, -2.16f, 2.6f)
                    curveToRelative(-1.69f, 0.23f, -3.11f, -1.25f, -2.8f, -2.95f)
                    curveToRelative(0.2f, -1.1f, 1.18f, -1.95f, 2.3f, -2.02f)
                    curveToRelative(0.63f, -0.04f, 1.2f, 0.16f, 1.66f, 0.51f)
                    lineTo(14.0f, 6.0f)
                    curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(-0.45f, 1.0f, -1.0f, 1.0f)
                    close()
                    moveTo(3.0f, 6.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(13.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    horizontalLineToRelative(13.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(5.0f, 20.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(4.0f, 7.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    close()
                }
            }
        return _libraryMusic!!
    }

private var _libraryMusic: ImageVector? = null

public val Icons.Rounded.Lyrics: ImageVector
    get() {
        if (_lyrics != null) {
            return _lyrics!!
        }
        _lyrics =
            materialIcon(name = "Rounded.Lyrics") {
                materialPath {
                    moveTo(14.0f, 9.0f)
                    curveToRelative(0.0f, -2.04f, 1.24f, -3.79f, 3.0f, -4.57f)
                    verticalLineTo(4.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineTo(4.0f)
                    curveTo(2.9f, 2.0f, 2.01f, 2.9f, 2.01f, 4.0f)
                    lineTo(2.0f, 22.0f)
                    lineToRelative(4.0f, -4.0f)
                    horizontalLineToRelative(9.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    verticalLineToRelative(-2.42f)
                    curveTo(15.24f, 12.8f, 14.0f, 11.05f, 14.0f, 9.0f)
                    close()
                    moveTo(10.0f, 14.0f)
                    horizontalLineTo(6.0f)
                    verticalLineToRelative(-2.0f)
                    horizontalLineToRelative(4.0f)
                    verticalLineTo(14.0f)
                    close()
                    moveTo(13.0f, 11.0f)
                    horizontalLineTo(6.0f)
                    verticalLineTo(9.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineTo(11.0f)
                    close()
                    moveTo(13.0f, 8.0f)
                    horizontalLineTo(6.0f)
                    verticalLineTo(6.0f)
                    horizontalLineToRelative(7.0f)
                    verticalLineTo(8.0f)
                    close()
                }
                materialPath {
                    moveTo(20.0f, 6.18f)
                    curveTo(19.69f, 6.07f, 19.35f, 6.0f, 19.0f, 6.0f)
                    curveToRelative(-1.66f, 0.0f, -3.0f, 1.34f, -3.0f, 3.0f)
                    curveToRelative(0.0f, 1.66f, 1.34f, 3.0f, 3.0f, 3.0f)
                    reflectiveCurveToRelative(3.0f, -1.34f, 3.0f, -3.0f)
                    verticalLineTo(3.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineTo(1.0f)
                    horizontalLineToRelative(-4.0f)
                    verticalLineTo(6.18f)
                    close()
                }
            }
        return _lyrics!!
    }

private var _lyrics: ImageVector? = null

public val Icons.Rounded.MusicNote: ImageVector
    get() {
        if (_musicNote != null) {
            return _musicNote!!
        }
        _musicNote =
            materialIcon(name = "Rounded.MusicNote") {
                materialPath {
                    moveTo(12.0f, 5.0f)
                    verticalLineToRelative(8.55f)
                    curveToRelative(-0.94f, -0.54f, -2.1f, -0.75f, -3.33f, -0.32f)
                    curveToRelative(-1.34f, 0.48f, -2.37f, 1.67f, -2.61f, 3.07f)
                    curveToRelative(-0.46f, 2.74f, 1.86f, 5.08f, 4.59f, 4.65f)
                    curveToRelative(1.96f, -0.31f, 3.35f, -2.11f, 3.35f, -4.1f)
                    verticalLineTo(7.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
                    horizontalLineToRelative(-2.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    close()
                }
            }
        return _musicNote!!
    }

private var _musicNote: ImageVector? = null

public val Icons.Rounded.Pause: ImageVector
    get() {
        if (_pause != null) {
            return _pause!!
        }
        _pause =
            materialIcon(name = "Rounded.Pause") {
                materialPath {
                    moveTo(8.0f, 19.0f)
                    curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(10.0f, 7.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    close()
                    moveTo(14.0f, 7.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f)
                    reflectiveCurveToRelative(2.0f, -0.9f, 2.0f, -2.0f)
                    lineTo(18.0f, 7.0f)
                    curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f)
                    reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
                    close()
                }
            }
        return _pause!!
    }

private var _pause: ImageVector? = null

public val Icons.Rounded.QueueMusic: ImageVector
    get() {
        if (_queueMusic != null) {
            return _queueMusic!!
        }
        _queueMusic =
            materialIcon(name = "Rounded.QueueMusic") {
                materialPath {
                    moveTo(14.0f, 6.0f)
                    lineTo(4.0f, 6.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(0.45f, 1.0f, 1.0f, 1.0f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    close()
                    moveTo(14.0f, 10.0f)
                    lineTo(4.0f, 10.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(0.45f, 1.0f, 1.0f, 1.0f)
                    horizontalLineToRelative(10.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    close()
                    moveTo(4.0f, 16.0f)
                    horizontalLineToRelative(6.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    lineTo(4.0f, 14.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(0.45f, 1.0f, 1.0f, 1.0f)
                    close()
                    moveTo(19.0f, 6.0f)
                    curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f)
                    verticalLineToRelative(6.18f)
                    curveToRelative(-0.31f, -0.11f, -0.65f, -0.18f, -1.0f, -0.18f)
                    curveToRelative(-1.84f, 0.0f, -3.28f, 1.64f, -2.95f, 3.54f)
                    curveToRelative(0.21f, 1.21f, 1.2f, 2.2f, 2.41f, 2.41f)
                    curveToRelative(1.9f, 0.33f, 3.54f, -1.11f, 3.54f, -2.95f)
                    lineTo(19.0f, 8.0f)
                    horizontalLineToRelative(2.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(-0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-2.0f)
                    close()
                }
            }
        return _queueMusic!!
    }

private var _queueMusic: ImageVector? = null

public val Icons.Rounded.Repeat: ImageVector
    get() {
        if (_repeat != null) {
            return _repeat!!
        }
        _repeat =
            materialIcon(name = "Rounded.Repeat") {
                materialPath {
                    moveTo(7.0f, 7.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(1.79f)
                    curveToRelative(0.0f, 0.45f, 0.54f, 0.67f, 0.85f, 0.35f)
                    lineToRelative(2.79f, -2.79f)
                    curveToRelative(0.2f, -0.2f, 0.2f, -0.51f, 0.0f, -0.71f)
                    lineToRelative(-2.79f, -2.79f)
                    curveToRelative(-0.31f, -0.31f, -0.85f, -0.09f, -0.85f, 0.36f)
                    lineTo(17.0f, 5.0f)
                    lineTo(6.0f, 5.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(7.0f, 7.0f)
                    close()
                    moveTo(17.0f, 17.0f)
                    lineTo(7.0f, 17.0f)
                    verticalLineToRelative(-1.79f)
                    curveToRelative(0.0f, -0.45f, -0.54f, -0.67f, -0.85f, -0.35f)
                    lineToRelative(-2.79f, 2.79f)
                    curveToRelative(-0.2f, 0.2f, -0.2f, 0.51f, 0.0f, 0.71f)
                    lineToRelative(2.79f, 2.79f)
                    curveToRelative(0.31f, 0.31f, 0.85f, 0.09f, 0.85f, -0.36f)
                    lineTo(7.0f, 19.0f)
                    horizontalLineToRelative(11.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-4.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(3.0f)
                    close()
                }
            }
        return _repeat!!
    }

private var _repeat: ImageVector? = null

public val Icons.Rounded.RepeatOne: ImageVector
    get() {
        if (_repeatOne != null) {
            return _repeatOne!!
        }
        _repeatOne =
            materialIcon(name = "Rounded.RepeatOne") {
                materialPath {
                    moveTo(7.0f, 7.0f)
                    horizontalLineToRelative(10.0f)
                    verticalLineToRelative(1.79f)
                    curveToRelative(0.0f, 0.45f, 0.54f, 0.67f, 0.85f, 0.35f)
                    lineToRelative(2.79f, -2.79f)
                    curveToRelative(0.2f, -0.2f, 0.2f, -0.51f, 0.0f, -0.71f)
                    lineToRelative(-2.79f, -2.79f)
                    curveToRelative(-0.31f, -0.31f, -0.85f, -0.09f, -0.85f, 0.36f)
                    lineTo(17.0f, 5.0f)
                    lineTo(6.0f, 5.0f)
                    curveToRelative(-0.55f, 0.0f, -1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(4.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    lineTo(7.0f, 7.0f)
                    close()
                    moveTo(17.0f, 17.0f)
                    lineTo(7.0f, 17.0f)
                    verticalLineToRelative(-1.79f)
                    curveToRelative(0.0f, -0.45f, -0.54f, -0.67f, -0.85f, -0.35f)
                    lineToRelative(-2.79f, 2.79f)
                    curveToRelative(-0.2f, 0.2f, -0.2f, 0.51f, 0.0f, 0.71f)
                    lineToRelative(2.79f, 2.79f)
                    curveToRelative(0.31f, 0.31f, 0.85f, 0.09f, 0.85f, -0.36f)
                    lineTo(7.0f, 19.0f)
                    horizontalLineToRelative(11.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-4.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    verticalLineToRelative(3.0f)
                    close()
                    moveTo(13.0f, 14.25f)
                    lineTo(13.0f, 9.81f)
                    curveToRelative(0.0f, -0.45f, -0.36f, -0.81f, -0.81f, -0.81f)
                    curveToRelative(-0.13f, 0.0f, -0.25f, 0.03f, -0.36f, 0.09f)
                    lineToRelative(-1.49f, 0.74f)
                    curveToRelative(-0.21f, 0.1f, -0.34f, 0.32f, -0.34f, 0.55f)
                    curveToRelative(0.0f, 0.34f, 0.28f, 0.62f, 0.62f, 0.62f)
                    horizontalLineToRelative(0.88f)
                    verticalLineToRelative(3.25f)
                    curveToRelative(0.0f, 0.41f, 0.34f, 0.75f, 0.75f, 0.75f)
                    reflectiveCurveToRelative(0.75f, -0.34f, 0.75f, -0.75f)
                    close()
                }
            }
        return _repeatOne!!
    }

private var _repeatOne: ImageVector? = null

public val Icons.Rounded.Shuffle: ImageVector
    get() {
        if (_shuffle != null) {
            return _shuffle!!
        }
        _shuffle =
            materialIcon(name = "Rounded.Shuffle") {
                materialPath {
                    moveTo(10.59f, 9.17f)
                    lineTo(6.12f, 4.7f)
                    curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0.0f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0.0f, 1.41f)
                    lineToRelative(4.46f, 4.46f)
                    lineToRelative(1.42f, -1.4f)
                    close()
                    moveTo(15.35f, 4.85f)
                    lineToRelative(1.19f, 1.19f)
                    lineTo(4.7f, 17.88f)
                    curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0.0f, 1.41f)
                    curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0.0f)
                    lineTo(17.96f, 7.46f)
                    lineToRelative(1.19f, 1.19f)
                    curveToRelative(0.31f, 0.31f, 0.85f, 0.09f, 0.85f, -0.36f)
                    lineTo(20.0f, 4.5f)
                    curveToRelative(0.0f, -0.28f, -0.22f, -0.5f, -0.5f, -0.5f)
                    horizontalLineToRelative(-3.79f)
                    curveToRelative(-0.45f, 0.0f, -0.67f, 0.54f, -0.36f, 0.85f)
                    close()
                    moveTo(14.83f, 13.41f)
                    lineToRelative(-1.41f, 1.41f)
                    lineToRelative(3.13f, 3.13f)
                    lineToRelative(-1.2f, 1.2f)
                    curveToRelative(-0.31f, 0.31f, -0.09f, 0.85f, 0.36f, 0.85f)
                    horizontalLineToRelative(3.79f)
                    curveToRelative(0.28f, 0.0f, 0.5f, -0.22f, 0.5f, -0.5f)
                    verticalLineToRelative(-3.79f)
                    curveToRelative(0.0f, -0.45f, -0.54f, -0.67f, -0.85f, -0.35f)
                    lineToRelative(-1.19f, 1.19f)
                    lineToRelative(-3.13f, -3.14f)
                    close()
                }
            }
        return _shuffle!!
    }

private var _shuffle: ImageVector? = null

public val Icons.Rounded.SkipNext: ImageVector
    get() {
        if (_skipNext != null) {
            return _skipNext!!
        }
        _skipNext =
            materialIcon(name = "Rounded.SkipNext") {
                materialPath {
                    moveTo(7.58f, 16.89f)
                    lineToRelative(5.77f, -4.07f)
                    curveToRelative(0.56f, -0.4f, 0.56f, -1.24f, 0.0f, -1.63f)
                    lineTo(7.58f, 7.11f)
                    curveTo(6.91f, 6.65f, 6.0f, 7.12f, 6.0f, 7.93f)
                    verticalLineToRelative(8.14f)
                    curveToRelative(0.0f, 0.81f, 0.91f, 1.28f, 1.58f, 0.82f)
                    close()
                    moveTo(16.0f, 7.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    reflectiveCurveToRelative(1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineTo(7.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    reflectiveCurveToRelative(-1.0f, 0.45f, -1.0f, 1.0f)
                    close()
                }
            }
        return _skipNext!!
    }

private var _skipNext: ImageVector? = null

public val Icons.Rounded.SkipPrevious: ImageVector
    get() {
        if (_skipPrevious != null) {
            return _skipPrevious!!
        }
        _skipPrevious =
            materialIcon(name = "Rounded.SkipPrevious") {
                materialPath {
                    moveTo(7.0f, 6.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, 0.45f, 1.0f, 1.0f)
                    verticalLineToRelative(10.0f)
                    curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    lineTo(6.0f, 7.0f)
                    curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
                    close()
                    moveTo(10.66f, 12.82f)
                    lineToRelative(5.77f, 4.07f)
                    curveToRelative(0.66f, 0.47f, 1.58f, -0.01f, 1.58f, -0.82f)
                    lineTo(18.01f, 7.93f)
                    curveToRelative(0.0f, -0.81f, -0.91f, -1.28f, -1.58f, -0.82f)
                    lineToRelative(-5.77f, 4.07f)
                    curveToRelative(-0.57f, 0.4f, -0.57f, 1.24f, 0.0f, 1.64f)
                    close()
                }
            }
        return _skipPrevious!!
    }

private var _skipPrevious: ImageVector? = null

public val Icons.Rounded.Timer: ImageVector
    get() {
        if (_timer != null) {
            return _timer!!
        }
        _timer =
            materialIcon(name = "Rounded.Timer") {
                materialPath {
                    moveTo(10.0f, 3.0f)
                    horizontalLineToRelative(4.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    curveToRelative(0.0f, -0.55f, -0.45f, -1.0f, -1.0f, -1.0f)
                    horizontalLineToRelative(-4.0f)
                    curveTo(9.45f, 1.0f, 9.0f, 1.45f, 9.0f, 2.0f)
                    curveTo(9.0f, 2.55f, 9.45f, 3.0f, 10.0f, 3.0f)
                    close()
                }
                materialPath {
                    moveTo(19.03f, 7.39f)
                    lineToRelative(0.75f, -0.75f)
                    curveToRelative(0.38f, -0.38f, 0.39f, -1.01f, 0.0f, -1.4f)
                    curveToRelative(0.0f, 0.0f, -0.01f, -0.01f, -0.01f, -0.01f)
                    curveToRelative(-0.39f, -0.39f, -1.01f, -0.38f, -1.4f, 0.0f)
                    lineToRelative(-0.75f, 0.75f)
                    curveTo(16.07f, 4.74f, 14.12f, 4.0f, 12.0f, 4.0f)
                    curveToRelative(-4.8f, 0.0f, -8.88f, 3.96f, -9.0f, 8.76f)
                    curveTo(2.87f, 17.84f, 6.94f, 22.0f, 12.0f, 22.0f)
                    curveToRelative(4.98f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
                    curveTo(21.0f, 10.88f, 20.26f, 8.93f, 19.03f, 7.39f)
                    close()
                    moveTo(13.0f, 13.0f)
                    curveToRelative(0.0f, 0.55f, -0.45f, 1.0f, -1.0f, 1.0f)
                    reflectiveCurveToRelative(-1.0f, -0.45f, -1.0f, -1.0f)
                    verticalLineTo(9.0f)
                    curveToRelative(0.0f, -0.55f, 0.45f, -1.0f, 1.0f, -1.0f)
                    reflectiveCurveToRelative(1.0f, 0.45f, 1.0f, 1.0f)
                    verticalLineTo(13.0f)
                    close()
                }
            }
        return _timer!!
    }

private var _timer: ImageVector? = null

public val Icons.Rounded.Mic: ImageVector
    get() {
        if (_mic != null) {
            return _mic!!
        }
        _mic =
            materialIcon(name = "Rounded.Mic") {
                materialPath {
                    moveTo(12.0f, 14.0f)
                    curveToRelative(1.66f, 0.0f, 3.0f, -1.34f, 3.0f, -3.0f)
                    verticalLineTo(5.0f)
                    curveToRelative(0.0f, -1.66f, -1.34f, -3.0f, -3.0f, -3.0f)
                    reflectiveCurveToRelative(-3.0f, 1.34f, -3.0f, 3.0f)
                    verticalLineToRelative(6.0f)
                    curveToRelative(0.0f, 1.66f, 1.34f, 3.0f, 3.0f, 3.0f)
                    close()
                }
                materialPath {
                    moveTo(17.3f, 11.0f)
                    curveToRelative(0.0f, 3.0f, -2.54f, 5.1f, -5.3f, 5.1f)
                    reflectiveCurveToRelative(-5.3f, -2.1f, -5.3f, -5.1f)
                    horizontalLineTo(5.0f)
                    curveToRelative(0.0f, 3.41f, 2.72f, 6.23f, 6.0f, 6.72f)
                    verticalLineTo(21.0f)
                    horizontalLineToRelative(2.0f)
                    verticalLineToRelative(-3.28f)
                    curveToRelative(3.28f, -0.49f, 6.0f, -3.31f, 6.0f, -6.72f)
                    horizontalLineToRelative(-1.7f)
                    close()
                }
            }
        return _mic!!
    }

private var _mic: ImageVector? = null

public val Icons.Rounded.Alarm: ImageVector
    get() {
        if (_alarm != null) {
            return _alarm!!
        }
        _alarm =
            materialIcon(name = "Rounded.Alarm") {
                materialPath {
                    moveTo(22.0f, 5.72f)
                    lineToRelative(-4.6f, -3.86f)
                    lineToRelative(-1.29f, 1.53f)
                    lineToRelative(4.6f, 3.86f)
                    close()
                }
                materialPath {
                    moveTo(7.88f, 3.39f)
                    lineTo(6.6f, 1.86f)
                    lineTo(2.0f, 5.71f)
                    lineToRelative(1.29f, 1.53f)
                    close()
                }
                materialPath {
                    moveTo(12.5f, 8.0f)
                    horizontalLineTo(11.0f)
                    verticalLineToRelative(6.0f)
                    lineToRelative(4.75f, 2.85f)
                    lineToRelative(0.75f, -1.23f)
                    lineToRelative(-4.0f, -2.37f)
                    close()
                }
                materialPath {
                    moveTo(12.0f, 4.0f)
                    curveToRelative(-4.97f, 0.0f, -9.0f, 4.03f, -9.0f, 9.0f)
                    reflectiveCurveToRelative(4.02f, 9.0f, 9.0f, 9.0f)
                    curveToRelative(4.97f, 0.0f, 9.0f, -4.03f, 9.0f, -9.0f)
                    reflectiveCurveToRelative(-4.03f, -9.0f, -9.0f, -9.0f)
                    close()
                    moveTo(12.0f, 20.0f)
                    curveToRelative(-3.87f, 0.0f, -7.0f, -3.13f, -7.0f, -7.0f)
                    reflectiveCurveToRelative(3.13f, -7.0f, 7.0f, -7.0f)
                    reflectiveCurveToRelative(7.0f, 3.13f, 7.0f, 7.0f)
                    reflectiveCurveToRelative(-3.13f, 7.0f, -7.0f, 7.0f)
                    close()
                }
            }
        return _alarm!!
    }

private var _alarm: ImageVector? = null

public val Icons.Rounded.DirectionsCar: ImageVector
    get() {
        if (_directionsCar != null) {
            return _directionsCar!!
        }
        _directionsCar =
            materialIcon(name = "Rounded.DirectionsCar") {
                materialPath {
                    moveTo(18.92f, 6.01f)
                    curveTo(18.72f, 5.42f, 18.16f, 5.0f, 17.5f, 5.0f)
                    horizontalLineToRelative(-11.0f)
                    curveToRelative(-0.66f, 0.0f, -1.21f, 0.42f, -1.42f, 1.01f)
                    lineTo(3.0f, 12.0f)
                    verticalLineToRelative(8.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    horizontalLineToRelative(1.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-1.0f)
                    horizontalLineToRelative(12.0f)
                    verticalLineToRelative(1.0f)
                    curveToRelative(0.0f, 0.55f, 0.45f, 1.0f, 1.0f, 1.0f)
                    horizontalLineToRelative(1.0f)
                    curveToRelative(0.55f, 0.0f, 1.0f, -0.45f, 1.0f, -1.0f)
                    verticalLineToRelative(-8.0f)
                    lineToRelative(-2.08f, -5.99f)
                    close()
                    moveTo(6.5f, 16.0f)
                    curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                    reflectiveCurveTo(5.67f, 13.0f, 6.5f, 13.0f)
                    reflectiveCurveTo(8.0f, 13.67f, 8.0f, 14.5f)
                    reflectiveCurveTo(7.33f, 16.0f, 6.5f, 16.0f)
                    close()
                    moveTo(17.5f, 16.0f)
                    curveToRelative(-0.83f, 0.0f, -1.5f, -0.67f, -1.5f, -1.5f)
                    reflectiveCurveToRelative(0.67f, -1.5f, 1.5f, -1.5f)
                    reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
                    reflectiveCurveToRelative(-0.67f, 1.5f, -1.5f, 1.5f)
                    close()
                }
                materialPath {
                    moveTo(5.0f, 11.0f)
                    lineToRelative(1.5f, -4.5f)
                    horizontalLineToRelative(11.0f)
                    lineTo(19.0f, 11.0f)
                    close()
                }
            }
        return _directionsCar!!
    }

private var _directionsCar: ImageVector? = null
