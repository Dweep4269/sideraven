/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import mozilla.components.ui.icons.R as iconsR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pt.dweep.sideraven.theme.SideravenTheme
import pt.dweep.sideraven.ui.menu.SideravenMenu
import pt.dweep.sideraven.ui.menu.SideravenMenuColors
import pt.dweep.sideraven.ui.menu.SideravenMenuExpandableItem
import pt.dweep.sideraven.ui.menu.SideravenMenuItem
import pt.dweep.sideraven.ui.menu.SideravenMenuTokens
import pt.dweep.sideraven.ui.menu.sideravenMenuColors

/** The shared Sideraven menu language (menu redesign ticket 01). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w1280dp-h800dp")
class SideravenMenuTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `panel and row tokens match the Zen menu design`() {
        assertEquals(20.dp, SideravenMenuTokens.PanelCorner)
        assertEquals(1.dp, SideravenMenuTokens.PanelStroke)
        assertEquals(6.dp, SideravenMenuTokens.PanelPadding)
        assertEquals(7.dp, SideravenMenuTokens.PanelElevation)
        assertTrue(SideravenMenuTokens.PanelElevation >= 6.dp)
        assertTrue(SideravenMenuTokens.PanelElevation <= 8.dp)
        assertEquals(48.dp, SideravenMenuTokens.RowMinHeight)
        assertEquals(14.dp, SideravenMenuTokens.RowCorner)
        assertEquals(12.dp, SideravenMenuTokens.RowHorizontalPadding)
        assertEquals(22.dp, SideravenMenuTokens.LeadingIconSize)
        assertEquals(0.38f, SideravenMenuTokens.DisabledAlpha, 0.0001f)
    }

    @Test
    fun `menu colors come from the current Material theme`() {
        var expected: ColorScheme? = null
        var actual: SideravenMenuColors? = null
        composeRule.setContent {
            SideravenTheme {
                expected = MaterialTheme.colorScheme
                actual = sideravenMenuColors()
            }
        }
        composeRule.runOnIdle {
            val scheme = requireNotNull(expected)
            val colors = requireNotNull(actual)
            assertEquals(scheme.surfaceContainer, colors.panel)
            assertEquals(scheme.outlineVariant, colors.border)
            assertEquals(scheme.surfaceContainerHigh, colors.rowPressed)
            assertEquals(scheme.onSurface, colors.text)
            assertEquals(scheme.onSurfaceVariant, colors.supportingText)
            assertEquals(scheme.onSurfaceVariant, colors.icon)
            assertEquals(scheme.primary, colors.active)
            assertEquals(scheme.onSurface.copy(alpha = SideravenMenuTokens.DisabledAlpha), colors.disabled)
            assertNotNull(colors)
        }
    }

    @Test
    fun `rows have a 48dp minimum touch target and keep their text and tags`() {
        composeRule.setContent {
            SideravenTheme {
                Box {
                    SideravenMenu(expanded = true, onDismissRequest = {}) {
                        SideravenMenuItem(
                            text = "More",
                            supportingText = "Supporting detail",
                            onClick = {},
                            testTag = "menu.row",
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("menu.row").assertExists().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("More").assertExists()
        composeRule.onNodeWithText("Supporting detail").assertExists()
    }

    @Test
    fun `disabled item exposes disabled semantics and ignores clicks`() {
        var clicks = 0
        composeRule.setContent {
            SideravenTheme {
                Box {
                    SideravenMenu(expanded = true, onDismissRequest = {}) {
                        SideravenMenuItem(
                            text = "Unavailable",
                            onClick = { clicks++ },
                            enabled = false,
                            testTag = "menu.disabled",
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag("menu.disabled").assertIsNotEnabled().performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun `leading and trailing icons render inside the row`() {
        composeRule.setContent {
            SideravenTheme {
                Box {
                    SideravenMenu(expanded = true, onDismissRequest = {}) {
                        SideravenMenuItem(
                            text = "Pinned",
                            onClick = {},
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(iconsR.drawable.mozac_ic_pin_24),
                                    contentDescription = "Leading icon",
                                )
                            },
                            trailingIcon = {
                                Icon(
                                    painter = painterResource(iconsR.drawable.mozac_ic_checkmark_24),
                                    contentDescription = "Trailing icon",
                                )
                            },
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithContentDescription("Leading icon", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithContentDescription("Trailing icon", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `expandable item toggles an in-place submenu and keeps its tag`() {
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            SideravenTheme {
                Box {
                    SideravenMenu(expanded = true, onDismissRequest = {}) {
                        SideravenMenuExpandableItem(
                            label = "Move to",
                            expanded = expanded,
                            onToggle = { expanded = !expanded },
                            icon = {
                                Icon(
                                    painter = painterResource(iconsR.drawable.mozac_ic_folder_arrow_right_24),
                                    contentDescription = null,
                                )
                            },
                            testTag = "menu.expandable",
                        )
                        if (expanded) {
                            SideravenMenuItem(
                                text = "Work",
                                onClick = {},
                                testTag = "menu.child",
                            )
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithTag("menu.expandable").assertExists()
        composeRule.onNodeWithTag("menu.child").assertDoesNotExist()
        composeRule.onNodeWithTag("menu.expandable").performClick()
        composeRule.onNodeWithTag("menu.child").assertExists()
        composeRule.onNodeWithTag("menu.expandable").performClick()
        composeRule.onNodeWithTag("menu.child").assertDoesNotExist()
    }

    @Test
    fun `rows expose the Button role to TalkBack`() {
        composeRule.setContent {
            SideravenTheme {
                Box {
                    SideravenMenu(expanded = true, onDismissRequest = {}) {
                        SideravenMenuItem(
                            text = "Close tab",
                            onClick = {},
                            testTag = "menu.row",
                        )
                    }
                }
            }
        }

        composeRule
            .onNodeWithTag("menu.row")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    @Test
    fun `expandable item exposes its expanded state and a decorative chevron`() {
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            SideravenTheme {
                Box {
                    SideravenMenu(expanded = true, onDismissRequest = {}) {
                        SideravenMenuExpandableItem(
                            label = "Move to",
                            expanded = expanded,
                            onToggle = { expanded = !expanded },
                            icon = {
                                Icon(
                                    painter = painterResource(iconsR.drawable.mozac_ic_folder_arrow_right_24),
                                    contentDescription = null,
                                )
                            },
                            testTag = "menu.expandable",
                        )
                    }
                }
            }
        }

        val row = composeRule.onNodeWithTag("menu.expandable")
        row
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
        assertTrue(
            "the chevron stays decorative",
            row.fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().isEmpty(),
        )
        row.performClick()
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Expanded"))
        row.performClick()
        row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Collapsed"))
    }

    @Test
    fun `menu panel and divider render together`() {
        composeRule.setContent {
            SideravenTheme {
                Box(Modifier.testTag("host")) {
                    SideravenMenu(expanded = true, onDismissRequest = {}, modifier = Modifier.testTag("menu.panel")) {
                        SideravenMenuItem(text = "Close tab", onClick = {})
                        pt.dweep.sideraven.ui.menu.SideravenMenuDivider()
                        SideravenMenuItem(text = "Close all tabs", onClick = {})
                    }
                }
            }
        }

        composeRule.onNodeWithTag("menu.panel").assertExists()
        composeRule.onNodeWithText("Close tab").assertExists()
        composeRule.onNodeWithText("Close all tabs").assertExists()
    }
}
