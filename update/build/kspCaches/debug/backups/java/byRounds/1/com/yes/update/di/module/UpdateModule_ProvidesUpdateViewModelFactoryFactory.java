package com.yes.update.di.module;

import com.yes.update.data.repository.UpdateRepository;
import com.yes.update.domain.usecase.CheckAppUpdateUseCase;
import com.yes.update.domain.usecase.StartAppUpdateUseCase;
import com.yes.update.presentation.mapper.MapperUI;
import com.yes.update.presentation.vm.UpdateViewModel;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;

@ScopeMetadata
@QualifierMetadata
@DaggerGenerated
@Generated(
    value = "dagger.internal.codegen.ComponentProcessor",
    comments = "https://dagger.dev"
)
@SuppressWarnings({
    "unchecked",
    "rawtypes",
    "KotlinInternal",
    "KotlinInternalInJava"
})
public final class UpdateModule_ProvidesUpdateViewModelFactoryFactory implements Factory<UpdateViewModel.Factory> {
  private final UpdateModule module;

  private final Provider<CheckAppUpdateUseCase> checkAppUpdateUseCaseProvider;

  private final Provider<StartAppUpdateUseCase> startAppUpdateUseCaseProvider;

  private final Provider<UpdateRepository> updateRepositoryProvider;

  private final Provider<MapperUI> mapperUIProvider;

  public UpdateModule_ProvidesUpdateViewModelFactoryFactory(UpdateModule module,
      Provider<CheckAppUpdateUseCase> checkAppUpdateUseCaseProvider,
      Provider<StartAppUpdateUseCase> startAppUpdateUseCaseProvider,
      Provider<UpdateRepository> updateRepositoryProvider, Provider<MapperUI> mapperUIProvider) {
    this.module = module;
    this.checkAppUpdateUseCaseProvider = checkAppUpdateUseCaseProvider;
    this.startAppUpdateUseCaseProvider = startAppUpdateUseCaseProvider;
    this.updateRepositoryProvider = updateRepositoryProvider;
    this.mapperUIProvider = mapperUIProvider;
  }

  @Override
  public UpdateViewModel.Factory get() {
    return providesUpdateViewModelFactory(module, checkAppUpdateUseCaseProvider.get(), startAppUpdateUseCaseProvider.get(), updateRepositoryProvider.get(), mapperUIProvider.get());
  }

  public static UpdateModule_ProvidesUpdateViewModelFactoryFactory create(UpdateModule module,
      Provider<CheckAppUpdateUseCase> checkAppUpdateUseCaseProvider,
      Provider<StartAppUpdateUseCase> startAppUpdateUseCaseProvider,
      Provider<UpdateRepository> updateRepositoryProvider, Provider<MapperUI> mapperUIProvider) {
    return new UpdateModule_ProvidesUpdateViewModelFactoryFactory(module, checkAppUpdateUseCaseProvider, startAppUpdateUseCaseProvider, updateRepositoryProvider, mapperUIProvider);
  }

  public static UpdateViewModel.Factory providesUpdateViewModelFactory(UpdateModule instance,
      CheckAppUpdateUseCase checkAppUpdateUseCase, StartAppUpdateUseCase startAppUpdateUseCase,
      UpdateRepository updateRepository, MapperUI mapperUI) {
    return Preconditions.checkNotNullFromProvides(instance.providesUpdateViewModelFactory(checkAppUpdateUseCase, startAppUpdateUseCase, updateRepository, mapperUI));
  }
}
