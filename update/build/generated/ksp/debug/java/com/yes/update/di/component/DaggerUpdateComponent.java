package com.yes.update.di.component;

import com.yes.shared.di.component.SharedComponent;
import com.yes.shared.presentation.vm.BaseDependency;
import com.yes.update.data.repository.UpdateRepository;
import com.yes.update.di.module.UpdateModule;
import com.yes.update.di.module.UpdateModule_ProvidesCheckAppUpdateUseCaseFactory;
import com.yes.update.di.module.UpdateModule_ProvidesDependencyFactory;
import com.yes.update.di.module.UpdateModule_ProvidesMapperUIFactory;
import com.yes.update.di.module.UpdateModule_ProvidesStartAppUpdateUseCaseFactory;
import com.yes.update.di.module.UpdateModule_ProvidesUpdateRepositoryFactory;
import com.yes.update.di.module.UpdateModule_ProvidesUpdateViewModelFactoryFactory;
import com.yes.update.domain.usecase.CheckAppUpdateUseCase;
import com.yes.update.domain.usecase.StartAppUpdateUseCase;
import com.yes.update.presentation.vm.UpdateViewModel;
import dagger.internal.DaggerGenerated;
import dagger.internal.Preconditions;
import javax.annotation.processing.Generated;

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
public final class DaggerUpdateComponent {
  private DaggerUpdateComponent() {
  }

  public static Builder builder() {
    return new Builder();
  }

  public static final class Builder {
    private UpdateModule updateModule;

    private SharedComponent sharedComponent;

    private Builder() {
    }

    public Builder updateModule(UpdateModule updateModule) {
      this.updateModule = Preconditions.checkNotNull(updateModule);
      return this;
    }

    public Builder sharedComponent(SharedComponent sharedComponent) {
      this.sharedComponent = Preconditions.checkNotNull(sharedComponent);
      return this;
    }

    public UpdateComponent build() {
      if (updateModule == null) {
        this.updateModule = new UpdateModule();
      }
      Preconditions.checkBuilderRequirement(sharedComponent, SharedComponent.class);
      return new UpdateComponentImpl(updateModule, sharedComponent);
    }
  }

  private static final class UpdateComponentImpl implements UpdateComponent {
    private final UpdateModule updateModule;

    private final SharedComponent sharedComponent;

    private final UpdateComponentImpl updateComponentImpl = this;

    private UpdateComponentImpl(UpdateModule updateModuleParam,
        SharedComponent sharedComponentParam) {
      this.updateModule = updateModuleParam;
      this.sharedComponent = sharedComponentParam;

    }

    private UpdateRepository updateRepository() {
      return UpdateModule_ProvidesUpdateRepositoryFactory.providesUpdateRepository(updateModule, Preconditions.checkNotNullFromComponent(sharedComponent.providesContext()));
    }

    private CheckAppUpdateUseCase checkAppUpdateUseCase() {
      return UpdateModule_ProvidesCheckAppUpdateUseCaseFactory.providesCheckAppUpdateUseCase(updateModule, Preconditions.checkNotNullFromComponent(sharedComponent.providesIoDispatcher()), updateRepository());
    }

    private StartAppUpdateUseCase startAppUpdateUseCase() {
      return UpdateModule_ProvidesStartAppUpdateUseCaseFactory.providesStartAppUpdateUseCase(updateModule, Preconditions.checkNotNullFromComponent(sharedComponent.providesIoDispatcher()), updateRepository());
    }

    private UpdateViewModel.Factory updateViewModelFactory() {
      return UpdateModule_ProvidesUpdateViewModelFactoryFactory.providesUpdateViewModelFactory(updateModule, checkAppUpdateUseCase(), startAppUpdateUseCase(), updateRepository(), UpdateModule_ProvidesMapperUIFactory.providesMapperUI(updateModule));
    }

    @Override
    public BaseDependency getDependency() {
      return UpdateModule_ProvidesDependencyFactory.providesDependency(updateModule, updateViewModelFactory());
    }
  }
}
