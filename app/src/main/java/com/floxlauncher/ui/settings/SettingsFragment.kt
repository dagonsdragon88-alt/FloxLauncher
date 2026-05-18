package com.floxlauncher.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.floxlauncher.R
import com.floxlauncher.data.model.Renderer
import com.floxlauncher.viewmodel.SettingsViewModel
import com.google.android.material.chip.ChipGroup
import com.google.android.material.slider.Slider
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText

class SettingsFragment : Fragment() {

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_settings, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // View references
        val sliderRam = view.findViewById<Slider>(R.id.slider_ram)
        val tvRamValue = view.findViewById<TextView>(R.id.tv_ram_value)
        val etJavaPath = view.findViewById<TextInputEditText>(R.id.et_java_path)
        val etGameDir = view.findViewById<TextInputEditText>(R.id.et_game_dir)
        val switchKeepOpen = view.findViewById<SwitchMaterial>(R.id.switch_keep_open)
        val switchCloseOnLaunch = view.findViewById<SwitchMaterial>(R.id.switch_close_on_launch)
        val switchSnapshots = view.findViewById<SwitchMaterial>(R.id.switch_show_snapshots)
        val chipGroupRenderer = view.findViewById<ChipGroup>(R.id.chip_group_renderer)
        val switchPerformance = view.findViewById<SwitchMaterial>(R.id.switch_performance_mode)

        // Observe settings
        viewModel.settings.observe(viewLifecycleOwner) { settings ->
            sliderRam?.value = settings.ramAllocationMb.toFloat()
            tvRamValue?.text = "${settings.ramAllocationMb} MB"
            etJavaPath?.setText(settings.javaPath)
            etGameDir?.setText(settings.gameDirectory)
            switchKeepOpen?.isChecked = settings.keepLauncherOpen
            switchCloseOnLaunch?.isChecked = settings.closeOnLaunch
            switchSnapshots?.isChecked = settings.showSnapshots
            switchPerformance?.isChecked = settings.performanceMode

            when (settings.renderer) {
                Renderer.HOLY_RENDER -> chipGroupRenderer?.check(R.id.chip_renderer_holy)
                Renderer.OPENGL -> chipGroupRenderer?.check(R.id.chip_renderer_opengl)
                Renderer.ZINK -> chipGroupRenderer?.check(R.id.chip_renderer_zink)
            }
        }

        // RAM slider
        sliderRam?.addOnChangeListener { _, value, _ ->
            viewModel.updateRam(value.toInt())
        }

        // Java path
        etJavaPath?.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                viewModel.updateJavaPath(etJavaPath.text?.toString() ?: "")
            }
        }

        // Game directory
        etGameDir?.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                viewModel.updateGameDirectory(etGameDir.text?.toString() ?: "")
            }
        }

        // Switches
        switchKeepOpen?.setOnCheckedChangeListener { _, checked ->
            viewModel.updateKeepLauncherOpen(checked)
        }
        switchCloseOnLaunch?.setOnCheckedChangeListener { _, checked ->
            viewModel.updateCloseOnLaunch(checked)
        }
        switchSnapshots?.setOnCheckedChangeListener { _, checked ->
            viewModel.updateShowSnapshots(checked)
        }
        switchPerformance?.setOnCheckedChangeListener { _, checked ->
            viewModel.updatePerformanceMode(checked)
        }

        // Renderer chips
        chipGroupRenderer?.setOnCheckedStateChangeListener { _, checkedIds ->
            when (checkedIds.firstOrNull()) {
                R.id.chip_renderer_holy -> viewModel.updateRenderer(Renderer.HOLY_RENDER)
                R.id.chip_renderer_opengl -> viewModel.updateRenderer(Renderer.OPENGL)
                R.id.chip_renderer_zink -> viewModel.updateRenderer(Renderer.ZINK)
            }
        }

        // Collapsible cards
        setupCollapsibleCard(view, R.id.header_java, R.id.content_java, R.id.ic_expand_java)
        setupCollapsibleCard(view, R.id.header_launcher, R.id.content_launcher, R.id.ic_expand_launcher)
        setupCollapsibleCard(view, R.id.header_game, R.id.content_game, R.id.ic_expand_game)

        viewModel.load()
    }

    private fun setupCollapsibleCard(view: View, headerId: Int, contentId: Int, iconId: Int) {
        val header = view.findViewById<View>(headerId) ?: return
        val content = view.findViewById<View>(contentId) ?: return
        val icon = view.findViewById<View>(iconId) ?: return

        header.setOnClickListener {
            if (content.visibility == View.VISIBLE) {
                content.visibility = View.GONE
                icon.rotation = 0f
            } else {
                content.visibility = View.VISIBLE
                icon.rotation = 180f
            }
        }
    }
}
