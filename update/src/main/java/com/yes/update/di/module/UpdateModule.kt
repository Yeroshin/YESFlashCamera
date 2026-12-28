package com.yes.update.di.module

import android.content.Context
import com.yes.shared.di.module.IoDispatcher
import com.yes.shared.presentation.vm.BaseDependency
import com.yes.update.data.repository.UpdateRepository
import com.yes.update.di.UpdateScope
import com.yes.update.domain.usecase.CheckAppUpdateUseCase
import com.yes.update.domain.usecase.StartAppUpdateUseCase
import com.yes.update.presentation.mapper.MapperUI
import com.yes.update.presentation.vm.UpdateViewModel
import dagger.Module
import dagger.Provides
import kotlinx.coroutines.CoroutineDispatcher

@Module
class UpdateModule {

    @Provides
    fun providesMapperUI(): MapperUI {
        return MapperUI()
    }

    @UpdateScope
    @Provides
    fun providesUpdateRepository(
        context: Context
    ): UpdateRepository {
        return UpdateRepository(context)
    }

    @UpdateScope
    @Provides
    fun providesCheckAppUpdateUseCase(
        @IoDispatcher dispatcher: CoroutineDispatcher,
        updateRepository: UpdateRepository
    ): CheckAppUpdateUseCase {
        return CheckAppUpdateUseCase(dispatcher, updateRepository)
    }

    @UpdateScope
    @Provides
    fun providesStartAppUpdateUseCase(
        @IoDispatcher dispatcher: CoroutineDispatcher,
        updateRepository: UpdateRepository
    ): StartAppUpdateUseCase {
        return StartAppUpdateUseCase(dispatcher, updateRepository)
    }

    @UpdateScope
    @Provides
    fun providesUpdateViewModelFactory(
        checkAppUpdateUseCase: CheckAppUpdateUseCase,
        startAppUpdateUseCase: StartAppUpdateUseCase,
        updateRepository: UpdateRepository,
        mapperUI: MapperUI
    ): UpdateViewModel.Factory {
        return UpdateViewModel.Factory(
            checkAppUpdateUseCase,
            startAppUpdateUseCase,
            updateRepository,
            mapperUI
        )
    }

    @Provides
    fun providesDependency(
        factory: UpdateViewModel.Factory
    ): BaseDependency {
        return BaseDependency(factory)
    }
}
