package com.yes.flashcamera

import android.app.Application
import com.yes.billing.di.component.DaggerBillingComponent
import com.yes.billing.di.module.BillingModule
import com.yes.billing.presentation.vm.BillingViewModel
import com.yes.camera.di.component.DaggerCameraComponent
import com.yes.camera.di.module.CameraModule
import com.yes.camera.presentation.vm.CameraViewModel
import com.yes.flashcamera.presentation.MainActivity
import com.yes.settings.di.component.DaggerSettingsComponent
import com.yes.settings.di.module.SettingsModule
import com.yes.settings.presentation.wm.SettingsViewModel
import com.yes.shared.di.component.DaggerSharedComponent
import com.yes.shared.di.module.SharedModule
import com.yes.shared.presentation.vm.BaseDependency
import com.yes.update.di.component.DaggerUpdateComponent
import com.yes.update.di.module.UpdateModule
import com.yes.update.presentation.vm.UpdateViewModel

class YESApplication:
    Application(),
    CameraViewModel.DependencyResolver,
    SettingsViewModel.DependencyResolver,
    BillingViewModel.DependencyResolver,
    UpdateViewModel.DependencyResolver {
    private val sharedModule by lazy {
        SharedModule(this)
    }
    private val sharedComponent by lazy {
        DaggerSharedComponent.builder()
            .sharedModule(sharedModule)
            .build()
    }
    private val cameraComponent by lazy {
        DaggerCameraComponent.builder()
            .cameraModule(CameraModule())
            .sharedComponent(sharedComponent)
            .build()
    }
    private val settingsComponent by lazy {
        DaggerSettingsComponent.builder()
            .settingsModule(SettingsModule())
            .sharedComponent(sharedComponent)
            .build()
    }
    private val billingComponent by lazy {
        DaggerBillingComponent.builder()
            .billingModule(BillingModule())
            .sharedComponent(sharedComponent)
            .build()
    }
    private val updateComponent by lazy {
        DaggerUpdateComponent.builder()
            .updateModule(UpdateModule())
            .sharedComponent(sharedComponent)
            .build()
    }


    override fun resolveCameraDependency(): BaseDependency {
        return cameraComponent.getDependency()
    }

    override fun resolveSettingsDependency(): BaseDependency {
        return settingsComponent.getDependency()
    }

    override fun resolveBillingDependency(): BaseDependency {
        return billingComponent.getDependency()
    }

    override fun resolveUpdateDependency(): BaseDependency {
        return updateComponent.getDependency()
    }
}
