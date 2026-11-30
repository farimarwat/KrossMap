package com.farimarwat.krossmap.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.cValue
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.MapKit.MKMapView
import platform.UIKit.NSLayoutConstraint
import platform.UIKit.UIAction
import platform.UIKit.UIBlurEffect
import platform.UIKit.UIBlurEffectStyle
import platform.UIKit.UIButton
import platform.UIKit.UIButtonConfiguration
import platform.UIKit.UIButtonConfigurationCornerStyleCapsule
import platform.UIKit.UIButtonTypeSystem
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIImage
import platform.UIKit.UIImageSymbolConfiguration
import platform.UIKit.UIImageSymbolWeightSemibold
import platform.UIKit.accessibilityLabel
import platform.UIKit.setAccessibilityLabel
import platform.UIKit.UILayoutConstraintAxisVertical
import platform.UIKit.UIStackView
import platform.UIKit.UIStackViewAlignmentCenter
import platform.UIKit.UIView

private const val BUTTON_SIZE = 48.0
private const val SPACING = 12.0
/** Added to the map's 8pt layout margin: 16pt from the edge, as on Android. */
private const val MARGIN = 8.0
private const val SYMBOL_POINT_SIZE = 17.0

/**
 * Native UIKit buttons for [KrossMapControl]s, placed inside the MKMapView so the glass
 * samples the map beneath it. Liquid Glass on iOS 26+, system blur material before that.
 */
@OptIn(ExperimentalForeignApi::class)
internal class NativeMapControls {

    private val stack = UIStackView().apply {
        axis = UILayoutConstraintAxisVertical
        spacing = SPACING
        alignment = UIStackViewAlignmentCenter
        translatesAutoresizingMaskIntoConstraints = false
    }

    private val buttons = mutableMapOf<String, UIButton>()
    private val rendered = mutableMapOf<String, ControlSpec>()
    private val handlers = mutableMapOf<String, () -> Unit>()

    private val glassAvailable: Boolean by lazy {
        NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(
            cValue<NSOperatingSystemVersion> {
                majorVersion = 26
                minorVersion = 0
                patchVersion = 0
            }
        )
    }

    fun attach(map: MKMapView) {
        map.addSubview(stack)
        NSLayoutConstraint.activateConstraints(
            listOf(
                // Layout margins include the map's contentPadding (see KrossMap).
                stack.trailingAnchor.constraintEqualToAnchor(
                    map.layoutMarginsGuide.trailingAnchor, constant = -MARGIN
                ),
                stack.bottomAnchor.constraintEqualToAnchor(
                    map.layoutMarginsGuide.bottomAnchor, constant = -MARGIN
                ),
            )
        )
    }

    fun detach() {
        stack.removeFromSuperview()
    }

    fun update(specs: List<ControlSpec>) {
        val keys = specs.mapTo(HashSet()) { it.key }
        (buttons.keys - keys).forEach { key ->
            buttons.remove(key)?.removeFromSuperview()
            rendered.remove(key)
            handlers.remove(key)
        }

        specs.forEach { spec ->
            // Handlers capture fresh state each composition; the button always calls the latest.
            handlers[spec.key] = spec.onClick
            val button = buttons.getOrPut(spec.key) { createButton(spec.key) }
            val previous = rendered[spec.key]
            if (previous == null ||
                previous.iosSymbol != spec.iosSymbol ||
                previous.isActive != spec.isActive ||
                previous.contentDescription != spec.contentDescription ||
                previous.icon != spec.icon
            ) {
                configure(button, spec)
                rendered[spec.key] = spec
            }
        }

        val desired = specs.mapNotNull { buttons[it.key] }
        val current = stack.arrangedSubviews.filterIsInstance<UIView>()
        if (current != desired) {
            current.forEach { it.removeFromSuperview() }
            desired.forEach { stack.addArrangedSubview(it) }
        }
    }

    private fun createButton(key: String): UIButton {
        val button = UIButton.buttonWithType(UIButtonTypeSystem)
        button.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activateConstraints(
            listOf(
                button.widthAnchor.constraintEqualToConstant(BUTTON_SIZE),
                button.heightAnchor.constraintEqualToConstant(BUTTON_SIZE),
            )
        )
        button.addAction(
            UIAction.actionWithHandler { _ -> handlers[key]?.invoke() },
            forControlEvents = UIControlEventTouchUpInside
        )
        return button
    }

    private fun configure(button: UIButton, spec: ControlSpec) {
        val config = baseConfiguration(spec.isActive)
        val image = UIImage.systemImageNamed(spec.iosSymbol)
        if (image != null) {
            config.image = image
            config.preferredSymbolConfigurationForImage =
                UIImageSymbolConfiguration.configurationWithPointSize(
                    SYMBOL_POINT_SIZE,
                    weight = UIImageSymbolWeightSemibold
                )
        } else {
            // Unknown symbol on this iOS version: fall back to the text label if there is one.
            config.title = (spec.icon as? ControlIcon.Label)?.text ?: "•"
        }
        config.cornerStyle = UIButtonConfigurationCornerStyleCapsule
        button.configuration = config
        button.setAccessibilityLabel(spec.contentDescription)
        button.selected = spec.isActive
    }

    private fun baseConfiguration(active: Boolean): UIButtonConfiguration {
        if (glassAvailable) {
            return if (active) {
                UIButtonConfiguration.prominentGlassButtonConfiguration()
            } else {
                UIButtonConfiguration.glassButtonConfiguration()
            }
        }
        if (active) return UIButtonConfiguration.filledButtonConfiguration()
        return UIButtonConfiguration.plainButtonConfiguration().apply {
            val bg = background
            bg.visualEffect = UIBlurEffect.effectWithStyle(UIBlurEffectStyle.UIBlurEffectStyleSystemMaterial)
            background = bg
        }
    }
}
