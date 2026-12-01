package com.yes.update.di.module;

import com.yes.update.data.repository.UpdateRepository;
import com.yes.update.domain.usecase.CheckAppUpdateUseCase;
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
public final class UpdateModule_ProvidesCheckAppUpdateUseCaseFactory implements Factory<CheckAppUpdateUseCase> {
  private final UpdateModule module;

  private final Provider<CoroutineDispatcher> dispatcherProvider;

  private final Provider<UpdateRepository> updateRepositoryProvider;

  public UpdateModule_ProvidesCheckAppUpdateUseCaseFactory(UpdateModule module,
      Provider<CoroutineDispatcher> dispatcherProvider,
      Provider<UpdateRepository> updateRepositoryProvider) {
    this.module = module;
    this.dispatcherProvider = dispatcherProvider;
    this.updateRepositoryProvider = updateRepositoryProvider;
  }

  @Override
  public CheckAppUpdateUseCase get() {
    return providesCheckAppUpdateUseCase(module, dispatcherProvider.get(), updateRepositoryProvider.get());
  }

  public static UpdateModule_ProvidesCheckAppUpdateUseCaseFactory create(UpdateModule module,
      Provider<CoroutineDispatcher> dispatcherProvider,
      Provider<UpdateRepository> updateRepositoryProvider) {
    return new UpdateModule_ProvidesCheckAppUpdateUseCaseFactory(module, dispatcherProvider, updateRepositoryProvider);
  }

  public static CheckAppUpdateUseCase providesCheckAppUpdateUseCase(UpdateModule instance,
      CoroutineDispatcher dispatcher, UpdateRepository updateRepository) {
    return Preconditions.checkNotNullFromProvides(instance.providesCheckAppUpdateUseCase(dispatcher, updateRepository));
  }
}
