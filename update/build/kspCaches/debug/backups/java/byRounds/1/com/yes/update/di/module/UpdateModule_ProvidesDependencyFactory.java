package com.yes.update.di.module;

import com.yes.shared.presentation.vm.BaseDependency;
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
public final class UpdateModule_ProvidesDependencyFactory implements Factory<BaseDependency> {
  private final UpdateModule module;

  private final Provider<UpdateViewModel.Factory> factoryProvider;

  public UpdateModule_ProvidesDependencyFactory(UpdateModule module,
      Provider<UpdateViewModel.Factory> factoryProvider) {
    this.module = module;
    this.factoryProvider = factoryProvider;
  }

  @Override
  public BaseDependency get() {
    return providesDependency(module, factoryProvider.get());
  }

  public static UpdateModule_ProvidesDependencyFactory create(UpdateModule module,
      Provider<UpdateViewModel.Factory> factoryProvider) {
    return new UpdateModule_ProvidesDependencyFactory(module, factoryProvider);
  }

  public static BaseDependency providesDependency(UpdateModule instance,
      UpdateViewModel.Factory factory) {
    return Preconditions.checkNotNullFromProvides(instance.providesDependency(factory));
  }
}
