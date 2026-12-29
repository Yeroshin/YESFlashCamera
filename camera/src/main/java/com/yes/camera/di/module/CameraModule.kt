package com.yes.camera.di.module

import android.content.Context
import android.content.Context.CAMERA_SERVICE
import android.hardware.camera2.CameraManager
import android.os.Build
import androidx.annotation.RequiresApi
import com.yes.camera.data.mapper.CameraMapper
import com.yes.camera.domain.repository.CameraRepository
import com.yes.camera.data.repository.CameraRepositoryImpl
import com.yes.camera.data.repository.HistogramFrameProcessor
import com.yes.camera.data.repository.FrameCaptureProcessorImpl
import com.yes.camera.domain.repository.FrameCaptureProcessor
import com.yes.camera.domain.repository.LumaProcessor
import com.yes.camera.domain.repository.ImageStorageRepository
import com.yes.camera.data.repository.ImageStorageRepositoryImpl
import com.yes.camera.domain.repository.LocationRepository
import com.yes.camera.data.repository.LocationRepositoryImpl
import com.yes.camera.data.repository.MediaEncoder
import com.yes.camera.data.repository.SettingsRepository
import com.yes.camera.di.CameraScope
import com.yes.camera.domain.usecase.ClearCapturedBitmapUseCase
import com.yes.camera.domain.usecase.CloseCameraUseCase
import com.yes.camera.domain.usecase.ExternalFlashCaptureUseCase
import com.yes.camera.domain.usecase.ExternalFlashDetectionHandler
import com.yes.camera.domain.usecase.ExternalFlashDetector
import com.yes.camera.domain.usecase.OpenCameraUseCase
import com.yes.camera.domain.usecase.SaveCapturedImageUseCase
import com.yes.camera.domain.usecase.SetInputCharacteristicsUseCase
import com.yes.camera.domain.usecase.SubscribeCameraSettingsUseCase
import com.yes.camera.domain.usecase.SubscribeCapturedPhotoUseCase
import com.yes.camera.presentation.mapper.MapperUI
import com.yes.camera.presentation.vm.CameraViewModel
import com.yes.camera.utils.AndroidResourceProvider
import com.yes.camera.utils.CameraLocationProvider
import com.yes.camera.utils.ResourceProvider
import com.yes.shared.data.dataSource.SettingsDataSource
import com.yes.shared.di.module.CameraDispatcher
import com.yes.shared.presentation.vm.BaseDependency
import com.yes.shared.utils.CameraThreadManager
import dagger.Module
import dagger.Provides
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

@Module
class CameraModule {
    @Provides
    fun providesAndroidResourceProvider(
        context: Context,
    ): ResourceProvider {
        return AndroidResourceProvider(
            context
        )
    }
    @Provides
    fun providesMapper(
        resources: ResourceProvider
    ): MapperUI {
        return MapperUI(
            resources
        )
    }
    @CameraScope
    @Provides
    fun providesMediaEncoder(
    ): MediaEncoder {
        return MediaEncoder()
    }

    @CameraScope
    @Provides
    fun providesCameraLocationProvider(
        context: Context
    ): CameraLocationProvider {
        return CameraLocationProvider(context)
    }

    @CameraScope
    @Provides
    fun providesLocationRepository(
        cameraLocationProvider: CameraLocationProvider
    ): LocationRepository {
        return LocationRepositoryImpl(cameraLocationProvider)
    }
    @CameraScope
    @Provides
    fun providesSubscribeHistogramUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        cameraRepository: CameraRepository,
        settingsRepository: SettingsRepository,
        histogramFrameProcessor: HistogramFrameProcessor
    ): SubscribeCameraSettingsUseCase {
        return SubscribeCameraSettingsUseCase(
            dispatcher,
            cameraRepository,
            settingsRepository,
            histogramFrameProcessor
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @Provides
    fun providesSubscribeCapturedPhotoUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        cameraRepository: CameraRepository
    ): SubscribeCapturedPhotoUseCase {
        return SubscribeCapturedPhotoUseCase(
            dispatcher,
            cameraRepository
        )
    }

    @CameraScope
    @Provides
    fun providesCameraMapper(): CameraMapper {
        return CameraMapper()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @CameraScope
    @Provides
    fun providesCameraRepository(
        cameraThreadManager: CameraThreadManager,
        context: Context,
        encoder: MediaEncoder,
        cameraMapper: CameraMapper
    ): CameraRepository {
        return CameraRepositoryImpl(
            cameraThreadManager,
            context,
            context.getSystemService(CAMERA_SERVICE) as CameraManager,
            encoder,
            cameraMapper
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @CameraScope
    @Provides
    fun providesImageStorageRepository(
        context: Context,
        cameraThreadManager: CameraThreadManager
    ): ImageStorageRepository {
        return ImageStorageRepositoryImpl(
            context,
            cameraThreadManager
        )
    }
    @CameraScope
    @Provides
    fun providesOpenCameraUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        cameraRepository: CameraRepository,
        settingsRepository: SettingsRepository,
        closeCameraUseCase: CloseCameraUseCase,
        locationRepository: LocationRepository,
        histogramProcessor: LumaProcessor,
        frameCaptureProcessor: FrameCaptureProcessor
    ): OpenCameraUseCase {
        return OpenCameraUseCase(
            dispatcher,
            cameraRepository,
            settingsRepository,
            closeCameraUseCase,
            locationRepository,
            histogramProcessor,
            frameCaptureProcessor
        )
    }
    @CameraScope
    @Provides
    fun providesCloseCameraUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        cameraRepository: CameraRepository,
        locationRepository: LocationRepository
    ): CloseCameraUseCase {
        return CloseCameraUseCase(
            dispatcher,
            cameraRepository,
            locationRepository
        )
    }
    @CameraScope
    @Provides
    fun providesSettingsRepository(
        settingsDataSource: SettingsDataSource
    ): SettingsRepository {
        return SettingsRepository(
            settingsDataSource
        )
    }

    @Provides
    fun providesExternalFlashCaptureUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        cameraRepository: CameraRepository
    ): ExternalFlashCaptureUseCase {
        return ExternalFlashCaptureUseCase(
            dispatcher,
            cameraRepository
        )
    }
    @CameraScope
    @Provides
    fun providesExternalFlashDetector(): ExternalFlashDetector {
        return ExternalFlashDetector()
    }
    @CameraScope
    @Provides
    fun providesExternalFlashDetectionHandler(
        cameraRepository: CameraRepository,
        settingsRepository: SettingsRepository,
        imageStorageRepository: ImageStorageRepository,
        locationRepository: LocationRepository,
        cameraMapper: CameraMapper,
        externalFlashDetector: ExternalFlashDetector
    ): ExternalFlashDetectionHandler {
        return ExternalFlashDetectionHandler(
            cameraRepository,
            settingsRepository,
            imageStorageRepository,
            locationRepository,
            cameraMapper,
            externalFlashDetector
        )
    }
    @CameraScope
    @Provides
    fun providesHistogramFrameProcessor(): HistogramFrameProcessor {
        return HistogramFrameProcessor()
    }

    @CameraScope
    @Provides
    fun providesLumaProcessor(
        histogramFrameProcessor: HistogramFrameProcessor
    ): LumaProcessor {
        return histogramFrameProcessor
    }

    @CameraScope
    @Provides
    fun providesFrameCaptureProcessor(): FrameCaptureProcessor {
        return FrameCaptureProcessorImpl()
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @CameraScope
    @Provides
    fun providesSetCharacteristicsUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        cameraRepository: CameraRepository,
        settingsRepository: SettingsRepository,
        imageStorageRepository: ImageStorageRepository,
        locationRepository: LocationRepository,
        cameraMapper: CameraMapper,
        externalFlashDetectionHandler: ExternalFlashDetectionHandler,
        frameCaptureProcessor: FrameCaptureProcessor,
        histogramProcessor: LumaProcessor
    ): SetInputCharacteristicsUseCase {
        return SetInputCharacteristicsUseCase(
            dispatcher,
            cameraRepository,
            settingsRepository,
            imageStorageRepository,
            locationRepository,
            externalFlashDetectionHandler,
            cameraMapper,
            frameCaptureProcessor = frameCaptureProcessor,
            histogramProcessor = histogramProcessor
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @Provides
    fun providesSaveCapturedImageUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        imageStorageRepository: ImageStorageRepository,
        locationRepository: LocationRepository
    ): SaveCapturedImageUseCase {
        return SaveCapturedImageUseCase(
            dispatcher,
            imageStorageRepository,
            locationRepository
        )
    }

    @Provides
    fun providesClearCapturedBitmapUseCase(
        @CameraDispatcher dispatcher: CoroutineDispatcher,
        cameraRepository: CameraRepository
    ): ClearCapturedBitmapUseCase {
        return ClearCapturedBitmapUseCase(
            dispatcher,
            cameraRepository
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    @CameraScope
    @Provides
    fun providesCameraViewModelFactory(
        mapper: MapperUI,
        openCameraUseCase: OpenCameraUseCase,
        closeCameraUseCase: CloseCameraUseCase,
        setInputCharacteristicsUseCase: SetInputCharacteristicsUseCase,
        saveCapturedImageUseCase: SaveCapturedImageUseCase,
        subscribeCameraSettingsUseCase: SubscribeCameraSettingsUseCase,
        clearCapturedBitmapUseCase: ClearCapturedBitmapUseCase,
        subscribeCapturedPhotoUseCase: SubscribeCapturedPhotoUseCase
    ): CameraViewModel.Factory {
        return CameraViewModel.Factory(
            mapper,
            openCameraUseCase,
            closeCameraUseCase,
            setInputCharacteristicsUseCase,
            saveCapturedImageUseCase,
            subscribeCameraSettingsUseCase,
            clearCapturedBitmapUseCase,
            subscribeCapturedPhotoUseCase
        )
    }

    @Provides
    fun providesDependency(
        factory: CameraViewModel.Factory,
    ): BaseDependency {
        return BaseDependency(
            factory
        )
    }
}
