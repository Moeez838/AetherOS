package com.aetheros.shell.data.di

import android.content.Context
import androidx.room.Room
import com.aetheros.shell.data.db.AetherDatabase
import com.aetheros.shell.security.crypto.PassphraseFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import net.sqlcipher.database.SupportFactory
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
        passphraseFactory: PassphraseFactory
    ): AetherDatabase {
        val factory = SupportFactory(passphraseFactory.sqlCipherPassphrase(), null, false)
        return Room.databaseBuilder(context, AetherDatabase::class.java, "aetheros.db")
            .openHelperFactory(factory)
            .fallbackToDestructiveMigration()
            .build()
    }
}
