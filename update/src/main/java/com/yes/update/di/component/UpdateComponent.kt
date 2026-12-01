package com.yes.update.di.component

import com.yes.shared.di.component.SharedComponent
import com.yes.shared.presentation.vm.BaseDependency
import com.yes.update.di.UpdateScope
import com.yes.update.di.module.UpdateModule
import dagger.Component

@UpdateScope
@Component(
    dependencies = [SharedComponent::class],
    modules = [
        UpdateModule::class
    ]
)
interface UpdateComponent {
    fun getDependency(): BaseDependency
}
