package com.example.mapapp.auth

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson

object UserManager {
    private const val PREFS_NAME = "user_prefs"
    private const val KEY_USER = "user"
    private lateinit var prefs: SharedPreferences
    private val gson = Gson()
    private var currentUser: User? = null
    private val unauthorizedListeners = mutableListOf<() -> Unit>()

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun addUnauthorizedListener(listener: () -> Unit) {
        unauthorizedListeners.add(listener)
    }

    fun removeUnauthorizedListener(listener: () -> Unit) {
        unauthorizedListeners.remove(listener)
    }

    fun notifyUnauthorized() {
        unauthorizedListeners.forEach { it() }
    }

    fun saveUser(user: User) {
        currentUser = user
        val userJson = gson.toJson(user)
        prefs.edit().putString(KEY_USER, userJson).apply()
    }

    fun loadUser(): User? {
        if (currentUser == null) {
            val userJson = prefs.getString(KEY_USER, null)
            currentUser = gson.fromJson(userJson, User::class.java)
        }
        return currentUser
    }

    fun signOut() {
        currentUser = null
        prefs.edit().remove(KEY_USER).apply()
    }

    fun getIdToken(): String? {
        return loadUser()?.idToken
    }
}
