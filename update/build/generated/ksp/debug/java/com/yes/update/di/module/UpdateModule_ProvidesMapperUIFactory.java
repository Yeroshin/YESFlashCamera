package com.yes.update.di.module;

import com.yes.update.presentation.mapper.MapperUI;
import dagger.internal.DaggerGenerated;
import dagger.internal.Factory;
import dagger.internal.Preconditions;
import dagger.internal.QualifierMetadata;
import dagger.internal.ScopeMetadata;
import javax.annotation.processing.Generated;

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
public final class UpdateModule_ProvidesMapperUIFactory implements Factory<MapperUI> {
  private final UpdateModule module;

  public UpdateModule_ProvidesMapperUIFactory(UpdateModule module) {
    this.module = module;
  }

  @Override
  public MapperUI get() {
    return providesMapperUI(module);
  }

  public static UpdateModule_ProvidesMapperUIFactory create(UpdateModule module) {
    return new UpdateModule_ProvidesMapperUIFactory(module);
  }

  public static MapperUI providesMapperUI(UpdateModule instance) {
    return Preconditions.checkNotNullFromProvides(instance.providesMapperUI());
  }
}
