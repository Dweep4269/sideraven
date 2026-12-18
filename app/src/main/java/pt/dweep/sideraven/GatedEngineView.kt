/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven

import mozilla.components.concept.engine.EngineSession
import mozilla.components.concept.engine.EngineView

/**
 * Wraps the browser's main [EngineView] for its SessionFeature so the split can pause the
 * SessionFeature's rendering without letting its lifecycle stop release the pinned main view.
 * The main view itself is still the same view: no re-parenting.
 */
class GatedEngineView(
    private val delegate: EngineView,
) : EngineView by delegate {
    /** When true, render and release calls from the SessionFeature are ignored. */
    var gated: Boolean = false

    override fun render(session: EngineSession) {
        if (!gated) delegate.render(session)
    }

    override fun release() {
        if (!gated) delegate.release()
    }
}
