package com.floxlauncher.ui.accounts

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.floxlauncher.R
import com.floxlauncher.data.model.Account
import com.floxlauncher.viewmodel.AccountsViewModel
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class AccountsFragment : Fragment() {

    private val viewModel: AccountsViewModel by viewModels()
    private var accountsAdapter: AccountListAdapter? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_accounts, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val rvAccounts = view.findViewById<RecyclerView>(R.id.rv_accounts)

        // Setup adapter
        accountsAdapter = AccountListAdapter(
            onAccountClick = { account -> viewModel.setActiveAccount(account.uuid) },
            onAccountLongClick = { account ->
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Remove Account")
                    .setMessage("Remove ${account.username}?")
                    .setPositiveButton("Remove") { _, _ -> viewModel.removeAccount(account.uuid) }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        )
        rvAccounts?.adapter = accountsAdapter
        rvAccounts?.layoutManager = LinearLayoutManager(context)

        // Observe
        viewModel.accounts.observe(viewLifecycleOwner) { accounts ->
            accountsAdapter?.submitList(accounts)
            view.findViewById<View>(R.id.layout_empty_state)?.visibility =
                if (accounts.isEmpty()) View.VISIBLE else View.GONE
        }

        viewModel.activeAccount.observe(viewLifecycleOwner) { active ->
            accountsAdapter?.setActiveUuid(active?.uuid)
        }

        // Microsoft sign-in
        view.findViewById<View>(R.id.card_microsoft_signin)?.setOnClickListener {
            viewModel.initiateMicrosoftAuth()
        }

        viewModel.msAuthUrl.observe(viewLifecycleOwner) { url ->
            // Open in browser/system WebView
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) {
                Toast.makeText(context, "No browser found", Toast.LENGTH_SHORT).show()
            }
        }

        viewModel.authResult.observe(viewLifecycleOwner) { result ->
            result?.let {
                it.onSuccess { account ->
                    Toast.makeText(context, "Signed in as ${account.username}", Toast.LENGTH_SHORT).show()
                }
                it.onFailure { error ->
                    Toast.makeText(context, "Auth failed: ${error.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        // Add local account
        view.findViewById<View>(R.id.card_local_account)?.setOnClickListener {
            showAddLocalAccountDialog()
        }

        viewModel.load()
    }

    private fun showAddLocalAccountDialog() {
        val input = EditText(requireContext()).apply {
            hint = "Username"
            setPadding(64, 32, 64, 16)
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Add Local Account")
            .setMessage("Enter a Minecraft username for offline play")
            .setView(input)
            .setPositiveButton("Add") { _, _ ->
                val username = input.text.toString().trim()
                if (username.isNotBlank()) {
                    viewModel.addLocalAccount(username)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Simple RecyclerView adapter for account cards.
     */
    private inner class AccountListAdapter(
        private val onAccountClick: (Account) -> Unit,
        private val onAccountLongClick: (Account) -> Unit
    ) : RecyclerView.Adapter<AccountListAdapter.ViewHolder>() {

        private var items: List<Account> = emptyList()
        private var activeUuid: String? = null

        fun submitList(list: List<Account>) {
            items = list
            notifyDataSetChanged()
        }

        fun setActiveUuid(uuid: String?) {
            activeUuid = uuid
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_account_card, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            holder.bind(items[position])
        }

        override fun getItemCount() = items.size

        inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            fun bind(account: Account) {
                itemView.findViewById<android.widget.TextView>(R.id.tv_account_name)?.text = account.username
                itemView.findViewById<android.widget.TextView>(R.id.tv_account_type)?.text = account.type.displayName
                itemView.findViewById<android.widget.TextView>(R.id.tv_account_status)?.text =
                    if (account.type == com.floxlauncher.data.model.AccountType.LOCAL) "Offline" else "Online"

                val isActive = account.uuid == activeUuid
                itemView.findViewById<View>(R.id.iv_active_indicator)?.visibility =
                    if (isActive) View.VISIBLE else View.GONE

                // Apply active card style
                if (isActive) {
                    (itemView as? com.google.android.material.card.MaterialCardView)?.apply {
                        strokeWidth = resources.getDimensionPixelSize(R.dimen.spacing_sm) / 2
                        strokeColor = resources.getColor(R.color.accent_primary, null)
                    }
                } else {
                    (itemView as? com.google.android.material.card.MaterialCardView)?.apply {
                        strokeWidth = resources.getDimensionPixelSize(R.dimen.spacing_sm) / 4
                        strokeColor = resources.getColor(R.color.border_subtle, null)
                    }
                }

                itemView.setOnClickListener { onAccountClick(account) }
                itemView.setOnLongClickListener { onAccountLongClick(account); true }
            }
        }
    }
}
