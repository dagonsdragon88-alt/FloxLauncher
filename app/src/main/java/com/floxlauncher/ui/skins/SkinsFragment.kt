package com.floxlauncher.ui.skins

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.floxlauncher.R
import com.floxlauncher.viewmodel.SkinsViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.switchmaterial.SwitchMaterial
import java.io.File

class SkinsFragment : Fragment() {

    private val viewModel: SkinsViewModel by viewModels()

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                // Copy URI to temp file and upload
                val context = requireContext()
                val tempFile = File(context.cacheDir, "selected_skin.png")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tempFile.outputStream().use { output -> input.copyTo(output) }
                }
                viewModel.uploadSkinFromFile(tempFile)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_skins, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ivSkinModel = view.findViewById<View>(R.id.view_skin_model)
        val progressSkin = view.findViewById<ProgressBar>(R.id.progress_skin_loading)
        val tvSkinName = view.findViewById<TextView>(R.id.tv_skin_name)
        val switchCape = view.findViewById<SwitchMaterial>(R.id.switch_cape_enabled)
        val tvNoCape = view.findViewById<TextView>(R.id.tv_no_cape)
        val ivCapePreview = view.findViewById<ImageView>(R.id.iv_cape_preview)

        // Observe skin bitmap
        viewModel.skinBitmap.observe(viewLifecycleOwner) { bitmap ->
            if (bitmap != null) {
                // Set bitmap to the skin preview container
                (ivSkinModel as? ImageView)?.setImageBitmap(bitmap)
            }
        }

        viewModel.profile.observe(viewLifecycleOwner) { profile ->
            tvSkinName?.text = profile?.skins?.firstOrNull()?.variant ?: "Default"
            val hasCape = profile?.capes?.isNotEmpty() == true
            tvNoCape?.visibility = if (hasCape) View.GONE else View.VISIBLE
            ivCapePreview?.visibility = if (hasCape) View.VISIBLE else View.GONE
        }

        viewModel.capeEnabled.observe(viewLifecycleOwner) { enabled ->
            switchCape?.isChecked = enabled
        }

        viewModel.uploadState.observe(viewLifecycleOwner) { state ->
            when (state) {
                is SkinsViewModel.UploadState.Uploading -> {
                    progressSkin?.visibility = View.VISIBLE
                }
                is SkinsViewModel.UploadState.Success -> {
                    progressSkin?.visibility = View.GONE
                    Toast.makeText(context, "Skin uploaded!", Toast.LENGTH_SHORT).show()
                }
                is SkinsViewModel.UploadState.Error -> {
                    progressSkin?.visibility = View.GONE
                    Toast.makeText(context, state.message, Toast.LENGTH_LONG).show()
                }
                else -> progressSkin?.visibility = View.GONE
            }
        }

        // Change Skin — file picker
        view.findViewById<View>(R.id.btn_change_skin)?.setOnClickListener {
            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/png"
            }
            filePickerLauncher.launch(intent)
        }

        // Skin from URL
        view.findViewById<View>(R.id.btn_skin_from_url)?.setOnClickListener {
            showSkinUrlDialog()
        }

        // Cape toggle
        switchCape?.setOnCheckedChangeListener { _, isChecked ->
            viewModel.toggleCape(isChecked)
        }

        // Select Cape
        view.findViewById<View>(R.id.btn_select_cape)?.setOnClickListener {
            showCapeSelectionDialog()
        }

        viewModel.load()
    }

    private fun showSkinUrlDialog() {
        val input = EditText(requireContext()).apply {
            hint = "https://textures.minecraft.net/texture/..."
            setPadding(64, 32, 64, 16)
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Import Skin from URL")
            .setMessage("Enter the URL of a .png skin file")
            .setView(input)
            .setPositiveButton("Upload") { _, _ ->
                val url = input.text.toString().trim()
                if (url.isNotBlank()) {
                    viewModel.uploadSkinFromUrl(url)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showCapeSelectionDialog() {
        val capes = viewModel.capes.value
        if (capes.isNullOrEmpty()) {
            Toast.makeText(context, "No capes available", Toast.LENGTH_SHORT).show()
            return
        }

        val names = capes.map { it.alias ?: it.id }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Select Cape")
            .setItems(names) { _, which ->
                viewModel.equipCape(capes[which].id)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
