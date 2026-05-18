package com.floxlauncher.ui.joystick

import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.floxlauncher.R
import com.floxlauncher.data.model.JoystickConfig
import com.floxlauncher.viewmodel.JoystickViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.sqrt

class JoystickConfigFragment : Fragment() {

    private val viewModel: JoystickViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_joystick_config, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val sliderOpacity = view.findViewById<Slider>(R.id.slider_opacity)
        val tvOpacityValue = view.findViewById<TextView>(R.id.tv_opacity_value)
        val sliderScale = view.findViewById<Slider>(R.id.slider_scale)
        val tvScaleValue = view.findViewById<TextView>(R.id.tv_scale_value)
        val tvKeybindForward = view.findViewById<TextView>(R.id.tv_keybind_forward)
        val tvKeybindBackward = view.findViewById<TextView>(R.id.tv_keybind_backward)
        val tvKeybindLeft = view.findViewById<TextView>(R.id.tv_keybind_left)
        val tvKeybindRight = view.findViewById<TextView>(R.id.tv_keybind_right)
        val tvCoords = view.findViewById<TextView>(R.id.tv_joystick_coords)
        val joystickKnob = view.findViewById<View>(R.id.view_joystick_knob)
        val joystickContainer = view.findViewById<FrameLayout>(R.id.container_joystick_touch)

        // Observe config
        viewModel.config.observe(viewLifecycleOwner) { config ->
            sliderOpacity?.value = config.opacity
            tvOpacityValue?.text = "${(config.opacity * 100).toInt()}%"
            sliderScale?.value = config.scale
            tvScaleValue?.text = "${(config.scale * 100).toInt()}%"
            tvKeybindForward?.text = JoystickConfig.keyCodeToName(config.forwardKey)
            tvKeybindBackward?.text = JoystickConfig.keyCodeToName(config.backwardKey)
            tvKeybindLeft?.text = JoystickConfig.keyCodeToName(config.leftKey)
            tvKeybindRight?.text = JoystickConfig.keyCodeToName(config.rightKey)

            // Update preview opacity
            joystickContainer?.alpha = config.opacity
            joystickContainer?.scaleX = config.scale
            joystickContainer?.scaleY = config.scale
        }

        viewModel.savedEvent.observe(viewLifecycleOwner) { saved ->
            if (saved) {
                Toast.makeText(context, "Joystick config saved", Toast.LENGTH_SHORT).show()
                findNavController().navigateUp()
            }
        }

        // Opacity slider
        sliderOpacity?.addOnChangeListener { _, value, _ ->
            viewModel.updateOpacity(value)
        }

        // Scale slider
        sliderScale?.addOnChangeListener { _, value, _ ->
            viewModel.updateScale(value)
        }

        // Keybind rows
        view.findViewById<View>(R.id.row_keybind_forward)?.setOnClickListener {
            showKeyCaptureDialog("forward") { viewModel.startKeyBind("forward") }
        }
        view.findViewById<View>(R.id.row_keybind_backward)?.setOnClickListener {
            showKeyCaptureDialog("backward") { viewModel.startKeyBind("backward") }
        }
        view.findViewById<View>(R.id.row_keybind_left)?.setOnClickListener {
            showKeyCaptureDialog("left") { viewModel.startKeyBind("left") }
        }
        view.findViewById<View>(R.id.row_keybind_right)?.setOnClickListener {
            showKeyCaptureDialog("right") { viewModel.startKeyBind("right") }
        }

        // Joystick touch preview
        joystickContainer?.setOnTouchListener { _, event ->
            val centerX = joystickContainer.width / 2f
            val centerY = joystickContainer.height / 2f
            val maxRadius = min(centerX, centerY) - 28f // half knob size

            when (event.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - centerX
                    val dy = event.y - centerY
                    val distance = sqrt(dx * dx + dy * dy)
                    val clampedDist = min(distance, maxRadius)
                    val angle = atan2(dy, dx)

                    val normX = (clampedDist / maxRadius) * kotlin.math.cos(angle)
                    val normY = (clampedDist / maxRadius) * kotlin.math.sin(angle)

                    joystickKnob?.translationX = clampedDist * kotlin.math.cos(angle)
                    joystickKnob?.translationY = clampedDist * kotlin.math.sin(angle)

                    tvCoords?.text = "X: ${"%.2f".format(normX)}  Y: ${"%.2f".format(-normY)}"
                }
                MotionEvent.ACTION_UP -> {
                    joystickKnob?.translationX = 0f
                    joystickKnob?.translationY = 0f
                    tvCoords?.text = "X: 0.00  Y: 0.00"
                }
            }
            true
        }

        // Back button
        view.findViewById<View>(R.id.btn_back)?.setOnClickListener {
            findNavController().navigateUp()
        }

        // Reset defaults
        view.findViewById<View>(R.id.btn_reset_keybinds)?.setOnClickListener {
            viewModel.resetToDefaults()
        }

        // Save
        view.findViewById<View>(R.id.btn_save_config)?.setOnClickListener {
            viewModel.save()
        }

        viewModel.load()
    }

    private fun showKeyCaptureDialog(direction: String, onStartBind: () -> Unit) {
        onStartBind()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Bind Key: ${direction.replaceFirstChar { it.uppercase() }}")
            .setMessage("Press any key on your keyboard...")
            .setNegativeButton("Cancel", null)
            .setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN) {
                    viewModel.onKeyPressed(keyCode)
                    true
                } else false
            }
            .show()
    }
}
