package com.ansh.prmaterial.di

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
    @Provides @Singleton
    fun firebaseAuth(@ApplicationContext context: Context): FirebaseAuth {
        requireFirebaseConfigured(context)
        return FirebaseAuth.getInstance()
    }

    @Provides @Singleton
    fun firestore(@ApplicationContext context: Context): FirebaseFirestore {
        requireFirebaseConfigured(context)
        return FirebaseFirestore.getInstance()
    }

    private fun requireFirebaseConfigured(context: Context) {
        check(FirebaseApp.getApps(context).isNotEmpty()) { "Firebase project setup is missing." }
    }
}
