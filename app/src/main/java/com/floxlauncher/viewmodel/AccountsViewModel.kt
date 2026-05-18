package com.floxlauncher.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.floxlauncher.data.model.Account
import com.floxlauncher.service.AccountManager

class AccountsViewModel(application: Application) : AndroidViewModel(application) {

    private val accountManager = AccountManager(application)

    private val _accounts = MutableLiveData<List<Account>>()
    val accounts: LiveData<List<Account>> = _accounts

    private val _activeAccount = MutableLiveData<Account?>()
    val activeAccount: LiveData<Account?> = _activeAccount

    private val _msAuthUrl = MutableLiveData<String>()
    val msAuthUrl: LiveData<String> = _msAuthUrl

    private val _authResult = MutableLiveData<Result<Account>?>()
    val authResult: LiveData<Result<Account>?> = _authResult

    fun load() {
        _accounts.value = accountManager.getAllAccounts()
        _activeAccount.value = accountManager.getActiveAccount()
    }

    fun addLocalAccount(username: String) {
        accountManager.addLocalAccount(username)
        load()
    }

    fun setActiveAccount(uuid: String) {
        accountManager.setActiveAccount(uuid)
        load()
    }

    fun removeAccount(uuid: String) {
        accountManager.removeAccount(uuid)
        load()
    }

    fun initiateMicrosoftAuth() {
        _msAuthUrl.value = accountManager.getMicrosoftAuthUrl()
    }

    fun completeMicrosoftAuth(authCode: String) {
        // Launch in coroutine from Activity context
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val result = accountManager.completeMicrosoftAuth(authCode)
            _authResult.postValue(result)
            load()
        }
    }
}
