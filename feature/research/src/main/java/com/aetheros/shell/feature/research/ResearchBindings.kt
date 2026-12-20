package com.aetheros.shell.feature.research

import com.aetheros.shell.ai.ports.ResearchPort
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ResearchBindings {
    @Binds
    @Singleton
    abstract fun research(impl: ResearchAgent): ResearchPort
}
