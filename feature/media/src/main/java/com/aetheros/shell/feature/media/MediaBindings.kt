package com.aetheros.shell.feature.media

import com.aetheros.shell.ai.ports.MediaPort
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MediaBindings {
    @Binds
    @Singleton
    abstract fun media(impl: MediaGenerationController): MediaPort
}
