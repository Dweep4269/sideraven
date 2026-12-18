/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

/** How the frame looks right now: whether content is framed, its colour and corner radius. */
data class FrameLook(
    val framed: Boolean = false,
    val color: Int = 0,
    val radiusPx: Float = 0f,
)
