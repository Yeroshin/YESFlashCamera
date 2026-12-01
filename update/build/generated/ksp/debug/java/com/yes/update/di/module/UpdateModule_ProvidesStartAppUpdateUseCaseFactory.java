package com.yes.update.di.module;

import com.yes.update.data.repository.UpdateRepository;
import com.yes.update.domain.usecase.StartAppUpdateUseCase;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;
import javax.inject.Provider;
import kotlinx.coroutines.CoroutineDispatcher;

@ScopeMetadata
@QualifierMetadata("com.yes.shared.di.module.IoDispatcher")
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
public final class UpdateModule_ProvidesStartAppUpdateUseCaseFactory implements Factory<StartAppUpdateUseCase> {
  private final UpdateModule module;

  private final Provider<CoroutineDispatcher> dispatcherProvider;

  private final Provider<UpdateRepository> updateRepositoryProvider;

  public UpdateModule_ProvidesStartAppUpdateUseCaseFactory(UpdateModule module,
      Provider<CoroutineDispatcher> dispatcherProvider,
      Provider<UpdateRepository> updateRepositoryProvider) {
    this.module = module;
    this.dispatcherProvider = dispatcherProvider;
    this.updateRepositoryProvider = updateRepositoryProvider;
  }

  @Override
  public StartAppUpdateUseCase get() {
    return providesStartAppUpdateUseCase(module, dispatcherProvider.get(), updateRepositoryProvider.get());
  }

  public static UpdateModule_ProvidesStartAppUpdateUseCaseFactory create(UpdateModule module,
      Provider<CoroutineDispatcher> dispatcherProvider,
      Provider<UpdateRepository> updateRepositoryProvider) {
    return new UpdateModule_ProvidesStartAppUpdateUseCaseFactory(module, dispatcherProvider, updateRepositoryProvider);
  }

  public static StartAppUpdateUseCase providesStartAppUpdateUseCase(UpdateModule instance,
      CoroutineDispatcher dispatcher, UpdateRepository updateRepository) {
    return Preconditions.checkNotNullFromProvides(instance.providesStartAppUpdateUseCase(dispatcher, updateRepository));
  }
}
