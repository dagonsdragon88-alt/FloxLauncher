package com.floxlauncher.ui.mods

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.floxlauncher.R
import com.floxlauncher.data.model.ModLoader
import com.floxlauncher.data.model.ModSource
import com.floxlauncher.viewmodel.ModsViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText

class ModsFragment : Fragment() {

    private val viewModel: ModsViewModel by viewModels()
    private var modsAdapter: ModSearchAdapter? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_mods, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val searchInput = view.findViewById<TextInputEditText>(R.id.et_search)
        val rvMods = view.findViewById<RecyclerView>(R.id.rv_mods)
        val progressLoading = view.findViewById<com.google.android.material.progressindicator.CircularProgressIndicator>(R.id.progress_mods_loading)
        val layoutEmpty = view.findViewById<View>(R.id.layout_mods_empty)
        val tabSource = view.findViewById<TabLayout>(R.id.tab_source)
        val chipGroupVersion = view.findViewById<ChipGroup>(R.id.chip_group_version)
        val chipGroupLoader = view.findViewById<ChipGroup>(R.id.chip_group_loader)
        val chipGroupSort = view.findViewById<ChipGroup>(R.id.chip_group_sort)

        // Setup RecyclerView
        modsAdapter = ModSearchAdapter { result -> viewModel.installMod(result) }
        rvMods?.adapter = modsAdapter
        rvMods?.layoutManager = GridLayoutManager(context, 2)

        // Observe results
        viewModel.searchResults.observe(viewLifecycleOwner) { results ->
            modsAdapter?.submitList(results)
            layoutEmpty?.visibility = if (results.isEmpty()) View.VISIBLE else View.GONE
        }

        viewModel.isLoading.observe(viewLifecycleOwner) { loading ->
            progressLoading?.visibility = if (loading) View.VISIBLE else View.GONE
        }

        viewModel.installProgress.observe(viewLifecycleOwner) { progress ->
            if (progress != null) {
                Toast.makeText(context, "Installing ${progress.first}: ${(progress.second * 100).toInt()}%", Toast.LENGTH_SHORT).show()
            }
        }

        // Source tabs
        tabSource?.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                when (tab?.position) {
                    0 -> viewModel.setSource(ModSource.CURSEFORGE)
                    1 -> viewModel.setSource(ModSource.MODRINTH)
                }
                val query = searchInput?.text?.toString() ?: ""
                if (query.isNotBlank()) viewModel.search(query)
            }
            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        // Filter chips
        chipGroupVersion?.setOnCheckedStateChangeListener { _, checkedIds ->
            updateFilters(chipGroupVersion, chipGroupLoader, searchInput)
        }
        chipGroupLoader?.setOnCheckedStateChangeListener { _, checkedIds ->
            updateFilters(chipGroupVersion, chipGroupLoader, searchInput)
        }

        // Search action
        searchInput?.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val query = searchInput.text?.toString() ?: ""
                updateFilters(chipGroupVersion, chipGroupLoader, searchInput)
                viewModel.search(query)
                true
            } else false
        }

        viewModel.load()
    }

    private fun updateFilters(
        versionGroup: ChipGroup?,
        loaderGroup: ChipGroup?,
        searchInput: TextInputEditText?
    ) {
        val gameVersion = when (versionGroup?.checkedChipId) {
            R.id.chip_version_1_21 -> "1.21.1"
            R.id.chip_version_1_20 -> "1.20.1"
            R.id.chip_version_1_19 -> "1.19.4"
            else -> "1.21.1"
        }
        val modLoader = when (loaderGroup?.checkedChipId) {
            R.id.chip_fabric -> ModLoader.FABRIC
            R.id.chip_quilt -> ModLoader.QUILT
            R.id.chip_forge -> ModLoader.FORGE
            else -> ModLoader.FABRIC
        }
        viewModel.setFilters(gameVersion, modLoader)
    }

    /**
     * RecyclerView adapter for mod search results.
     */
    private inner class ModSearchAdapter(
        private val onInstall: (ModsViewModel.ModSearchResult) -> Unit
    ) : RecyclerView.Adapter<ModSearchAdapter.ViewHolder>() {

        private var items: List<ModsViewModel.ModSearchResult> = emptyList()

        fun submitList(list: List<ModsViewModel.ModSearchResult>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_mod_card, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount() = items.size

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            fun bind(result: ModsViewModel.ModSearchResult) {
                itemView.findViewById<TextView>(R.id.tv_mod_name)?.text = result.name
                itemView.findViewById<TextView>(R.id.tv_mod_author)?.text = result.author ?: ""
                itemView.findViewById<TextView>(R.id.tv_mod_downloads)?.text = formatDownloads(result.downloads)

                val icon = itemView.findViewById<ImageView>(R.id.iv_mod_icon)
                if (result.iconUrl != null) {
                    Glide.with(itemView.context)
                        .load(result.iconUrl)
                        .placeholder(R.drawable.bg_surface_elevated)
                        .into(icon)
                }

                itemView.findViewById<MaterialButton>(R.id.btn_install_mod)?.setOnClickListener {
                    onInstall(result)
                }
            }

            private fun formatDownloads(count: Long): String {
                return when {
                    count >= 1_000_000 -> "${"%.1f".format(count / 1_000_000.0)}M"
                    count >= 1_000 -> "${"%.1f".format(count / 1_000.0)}K"
                    else -> count.toString()
                }
            }
        }
    }
}
