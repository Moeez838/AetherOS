package com.aetheros.shell.feature.files

import com.aetheros.shell.ai.ports.FilePort
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class FileBindings {
    @Binds
    @Singleton
    abstract fun files(impl: FileIntelligence): FilePort
}
