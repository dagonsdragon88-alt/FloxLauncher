package com.floxlauncher.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.floxlauncher.R
import com.floxlauncher.service.GameInstaller
import com.floxlauncher.service.GameLauncher
import com.floxlauncher.viewmodel.HomeViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator

class HomeFragment : Fragment() {

    private val viewModel: HomeViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val tvUsername = view.findViewById<TextView>(R.id.tv_username)
        val tvVersion = view.findViewById<TextView>(R.id.tv_version)
        val tvModloader = view.findViewById<TextView>(R.id.tv_modloader)
        val btnPlay = view.findViewById<MaterialButton>(R.id.btn_play)

        // Observe ViewModel
        viewModel.username.observe(viewLifecycleOwner) { name ->
            tvUsername?.text = name
        }

        viewModel.selectedVersion.observe(viewLifecycleOwner) { version ->
            tvVersion?.text = version
        }

        viewModel.selectedModLoader.observe(viewLifecycleOwner) { loader ->
            tvModloader?.text = loader
        }

        viewModel.isInstalling.observe(viewLifecycleOwner) { installing ->
            btnPlay?.text = if (installing) "Installing..." else getString(R.string.play)
            btnPlay?.isEnabled = !installing
        }

        viewModel.installState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is GameInstaller.InstallState.Downloading -> {
                    btnPlay?.text = "${state.phase} ${(state.progress * 100).toInt()}%"
                }
                is GameInstaller.InstallState.Error -> {
                    Toast.makeText(context, "Install error: ${state.message}", Toast.LENGTH_LONG).show()
                }
                else -> {}
            }
        }

        viewModel.launchState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is GameLauncher.LaunchState.Error -> {
                    Toast.makeText(context, "Launch error: ${state.message}", Toast.LENGTH_LONG).show()
                    btnPlay?.text = getString(R.string.play)
                    btnPlay?.isEnabled = true
                }
                is GameLauncher.LaunchState.Running -> {
                    btnPlay?.text = "Running..."
                    btnPlay?.isEnabled = false
                }
                is GameLauncher.LaunchState.Exited -> {
                    btnPlay?.text = getString(R.string.play)
                    btnPlay?.isEnabled = true
                    if (state.exitCode != 0) {
                        Toast.makeText(context, "Game exited with code ${state.exitCode}", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {}
            }
        }

        // Play button
        btnPlay?.setOnClickListener {
            val version = viewModel.selectedVersion.value ?: "1.21.1"
            viewModel.playOrInstall(version)
        }

        // Joystick config shortcut
        view.findViewById<View>(R.id.btn_joystick_config)?.setOnClickListener {
            findNavController().navigate(R.id.nav_joystick_config)
        }

        // Mods shortcut
        view.findViewById<View>(R.id.btn_quick_mods)?.setOnClickListener {
            findNavController().navigate(R.id.nav_mods)
        }

        // Load data
        viewModel.load()
        viewModel.loadAvailableVersions()
    }
}
