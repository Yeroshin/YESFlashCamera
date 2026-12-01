package com.yes.update.di.module;

import android.content.Context;
import com.yes.update.data.repository.UpdateRepository;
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
public final class UpdateModule_ProvidesUpdateRepositoryFactory implements Factory<UpdateRepository> {
  private final UpdateModule module;

  private final Provider<Context> contextProvider;

  public UpdateModule_ProvidesUpdateRepositoryFactory(UpdateModule module,
      Provider<Context> contextProvider) {
    this.module = module;
    this.contextProvider = contextProvider;
  }

  @Override
  public UpdateRepository get() {
    return providesUpdateRepository(module, contextProvider.get());
  }

  public static UpdateModule_ProvidesUpdateRepositoryFactory create(UpdateModule module,
      Provider<Context> contextProvider) {
    return new UpdateModule_ProvidesUpdateRepositoryFactory(module, contextProvider);
  }

  public static UpdateRepository providesUpdateRepository(UpdateModule instance, Context context) {
    return Preconditions.checkNotNullFromProvides(instance.providesUpdateRepository(context));
  }
}
