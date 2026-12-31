package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AudioMetadataInspector
import com.example.data.FFmpegConverterEngine
import com.example.data.FrameGenerator
import com.example.data.MediaStoreRepository
import com.example.data.PreferencesRepository
import com.example.model.AppDestination
import com.example.model.AudioBitrateOption
import com.example.model.BackgroundMode
import com.example.model.ConversionState
import com.example.model.ConverterUiState
import com.example.model.FormatUtils
import com.example.model.OutputResolution
import com.example.model.SolidColorPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class ConverterViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    private val engine = FFmpegConverterEngine()

    private val _uiState = MutableStateFlow(ConverterUiState())
    val uiState: StateFlow<ConverterUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var conversionStartElapsedMs: Long = 0L
    private var latestProcessedMs: Long = 0L
    private var latestSpeed: Double = 0.0
    private var tempWorkDir: File? = null

    init {
        viewModelScope.launch {
            val saved = prefsRepo.settingsFlow.first()
            _uiState.update {
                it.copy(
                    resolution = saved.resolution,
                    bitrateOption = saved.bitrateOption,
                    backgroundMode = saved.backgroundMode,
                    solidColorPreset = SolidColorPreset.byId(saved.solidColorId),
                )
            }
        }
        refreshLibrary()
    }

    fun navigateTo(destination: AppDestination) {
        _uiState.update { it.copy(currentDestination = destination) }
        if (destination == AppDestination.LIBRARY) {
            refreshLibrary()
        }
    }

    fun onAudioPicked(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingAudio = true,
                    inspectError = null,
                    conversionState = ConversionState.Idle,
                )
            }
            try {
                val track = AudioMetadataInspector.inspectAndCache(getApplication(), uri)
                val baseName = FormatUtils.sanitizeFilename(
                    track.displayName.substringBeforeLast('.'),
                    fallbackBase = "audio_export",
                )
                _uiState.update { current ->
                    val nextBgMode = when {
                        current.backgroundMode == BackgroundMode.ALBUM_ART && track.embeddedArtBytes == null ->
                            BackgroundMode.SOLID_COLOR
                        track.embeddedArtBytes != null && current.customImageUri == null ->
                            BackgroundMode.ALBUM_ART
                        else -> current.backgroundMode
                    }
                    current.copy(
                        selectedTrack = track,
                        isInspectingAudio = false,
                        outputFilename = baseName,
                        backgroundMode = nextBgMode,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isInspectingAudio = false,
                        inspectError = e.message ?: "Unable to read the selected audio file.",
                    )
                }
            }
        }
    }

    fun setBackgroundMode(mode: BackgroundMode) {
        _uiState.update { it.copy(backgroundMode = mode) }
        viewModelScope.launch { prefsRepo.saveBackgroundMode(mode) }
    }

    fun onCustomImagePicked(uri: Uri) {
        _uiState.update {
            it.copy(
                customImageUri = uri,
                backgroundMode = BackgroundMode.CUSTOM_IMAGE,
            )
        }
        viewModelScope.launch { prefsRepo.saveBackgroundMode(BackgroundMode.CUSTOM_IMAGE) }
    }

    fun setSolidColor(preset: SolidColorPreset) {
        _uiState.update {
            it.copy(
                solidColorPreset = preset,
                backgroundMode = BackgroundMode.SOLID_COLOR,
            )
        }
        viewModelScope.launch {
            prefsRepo.saveSolidColor(preset.id)
            prefsRepo.saveBackgroundMode(BackgroundMode.SOLID_COLOR)
        }
    }

    fun setResolution(resolution: OutputResolution) {
        _uiState.update { it.copy(resolution = resolution) }
        viewModelScope.launch { prefsRepo.saveResolution(resolution) }
    }

    fun setBitrateOption(option: AudioBitrateOption) {
        _uiState.update { it.copy(bitrateOption = option) }
        viewModelScope.launch { prefsRepo.saveBitrate(option) }
    }

    fun setOutputFilename(value: String) {
        _uiState.update { it.copy(outputFilename = value) }
    }

    fun startConversion() {
        val snapshot = _uiState.value
        val track = snapshot.selectedTrack ?: return
        if (snapshot.conversionState is ConversionState.Preparing ||
            snapshot.conversionState is ConversionState.Converting
        ) return

        val cleanName = FormatUtils.sanitizeFilename(
            snapshot.outputFilename,
            fallbackBase = FormatUtils.sanitizeFilename(track.displayName.substringBeforeLast('.')),
        )
        val audioStrategyLabel = if (snapshot.willUseStreamCopy) {
            "Stream Copy (AAC)"
        } else {
            val kbps = snapshot.bitrateOption.kbps ?: 192
            "AAC ${kbps}k"
        }

        _uiState.update {
            it.copy(
                outputFilename = cleanName,
                conversionState = ConversionState.Preparing("Rendering background frame…"),
            )
        }

        viewModelScope.launch {
            val app = getApplication<Application>()
            val workDir = File(app.cacheDir, "ffmpeg_work_${System.currentTimeMillis()}").apply {
                mkdirs()
            }
            tempWorkDir = workDir
            val bgFile: File
            try {
                bgFile = FrameGenerator.generateBackgroundFrame(
                    context = app,
                    mode = snapshot.backgroundMode,
                    resolution = snapshot.resolution,
                    embeddedArtBytes = track.embeddedArtBytes,
                    customImageUri = snapshot.customImageUri,
                    solidColorPreset = snapshot.solidColorPreset,
                    outputFile = File(workDir, "bg_frame.jpg"),
                )
            } catch (e: Exception) {
                workDir.deleteRecursively()
                _uiState.update {
                    it.copy(conversionState = ConversionState.Error("Failed to prepare background: ${e.message}"))
                }
                return@launch
            }

            conversionStartElapsedMs = SystemClock.elapsedRealtime()
            latestProcessedMs = 0L
            latestSpeed = 0.0

            _uiState.update {
                it.copy(
                    conversionState = ConversionState.Converting(
                        progress = 0.02f,
                        elapsedMs = 0L,
                        processedMs = 0L,
                        totalMs = track.durationMs,
                        speedMultiplier = 0.0,
                        audioStrategyLabel = audioStrategyLabel,
                    )
                )
            }

            val outFile = File(workDir, "$cleanName.mp4")
            startElapsedTicker(track.durationMs, audioStrategyLabel)

            engine.startConversion(
                request = FFmpegConverterEngine.ConversionRequest(
                    track = track,
                    backgroundImageFile = bgFile,
                    tempOutputFile = outFile,
                    bitrateOption = snapshot.bitrateOption,
                ),
                listener = object : FFmpegConverterEngine.Listener {
                    override fun onProgress(processedMs: Long, speedMultiplier: Double) {
                        latestProcessedMs = processedMs
                        latestSpeed = speedMultiplier
                    }

                    override fun onSuccess(tempOutputFile: File, usedStreamCopy: Boolean) {
                        stopElapsedTicker()
                        val totalElapsed = SystemClock.elapsedRealtime() - conversionStartElapsedMs
                        val sizeBytes = tempOutputFile.length()
                        viewModelScope.launch {
                            try {
                                val (uri, finalName) = MediaStoreRepository.saveMp4ToGallery(
                                    context = app,
                                    sourceFile = tempOutputFile,
                                    desiredBaseName = cleanName,
                                )
                                _uiState.update {
                                    it.copy(
                                        conversionState = ConversionState.Completed(
                                            outputUri = uri,
                                            outputFileName = finalName,
                                            outputSizeBytes = sizeBytes,
                                            elapsedMs = totalElapsed,
                                            usedStreamCopy = usedStreamCopy,
                                            resolutionLabel = snapshot.resolution.label,
                                        )
                                    )
                                }
                                refreshLibrary()
                            } catch (e: Exception) {
                                _uiState.update {
                                    it.copy(
                                        conversionState = ConversionState.Error(
                                            "Failed to save to Movies/AudioToMP4: ${e.message}"
                                        )
                                    )
                                }
                            } finally {
                                runCatching { workDir.deleteRecursively() }
                            }
                        }
                    }

                    override fun onCancelled() {
                        stopElapsedTicker()
                        runCatching { workDir.deleteRecursively() }
                        _uiState.update { it.copy(conversionState = ConversionState.Cancelled) }
                    }

                    override fun onError(errorMessage: String) {
                        stopElapsedTicker()
                        runCatching { workDir.deleteRecursively() }
                        _uiState.update {
                            it.copy(conversionState = ConversionState.Error(errorMessage))
                        }
                    }
                },
            )
        }
    }

    fun cancelConversion() {
        engine.cancelActive()
        stopElapsedTicker()
    }

    fun resetConversionBanner() {
        _uiState.update { it.copy(conversionState = ConversionState.Idle) }
    }

    fun refreshLibrary() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLibrary = true) }
            val items = MediaStoreRepository.loadConvertedVideos(getApplication())
            _uiState.update { it.copy(libraryItems = items, isLoadingLibrary = false) }
        }
    }

    fun deleteLibraryItem(uri: Uri) {
        viewModelScope.launch {
            MediaStoreRepository.deleteVideo(getApplication(), uri)
            refreshLibrary()
        }
    }

    private fun startElapsedTicker(totalDurationMs: Long, audioStrategyLabel: String) {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                val elapsed = SystemClock.elapsedRealtime() - conversionStartElapsedMs
                val ratio = if (totalDurationMs > 0L) {
                    (latestProcessedMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0.02f, 0.99f)
                } else {
                    0f
                }
                _uiState.update {
                    if (it.conversionState is ConversionState.Converting) {
                        it.copy(
                            conversionState = ConversionState.Converting(
                                progress = ratio,
                                elapsedMs = elapsed,
                                processedMs = latestProcessedMs,
                                totalMs = totalDurationMs,
                                speedMultiplier = latestSpeed,
                                audioStrategyLabel = audioStrategyLabel,
                            )
                        )
                    } else {
                        it
                    }
                }
                delay(120L)
            }
        }
    }

    private fun stopElapsedTicker() {
        timerJob?.cancel()
        timerJob = null
    }

    override fun onCleared() {
        super.onCleared()
        stopElapsedTicker()
        engine.cancelActive()
        runCatching { tempWorkDir?.deleteRecursively() }
        AudioMetadataInspector.clearCache(getApplication())
    }
}
