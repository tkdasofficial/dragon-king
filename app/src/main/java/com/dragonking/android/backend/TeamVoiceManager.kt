package com.dragonking.android.backend

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

interface VoiceAudioRouter {
    fun configureForVoiceCall(requestedRoute: VoiceAudioRoute): VoiceAudioRoute
    fun releaseToNormalAudio()
}

interface VoiceTransport {
    fun initialize(
        myUserId: String,
        iceServers: List<VoiceIceServer>,
        onSignalOutgoing: (targetUserId: String, signalType: String, payload: JSONObject) -> Unit,
        onPeerConnectionChanged: (peerUserId: String, state: VoiceConnectionStatus) -> Unit,
        onRemoteAudioActivity: (peerUserId: String, active: Boolean) -> Unit
    ): Boolean

    fun ensurePeerConnection(peerUserId: String, initiateOffer: Boolean)
    fun removePeerConnection(peerUserId: String)
    fun handleIncomingSignal(senderUserId: String, signalType: String, payload: JSONObject)
    fun setLocalMicEnabled(enabled: Boolean)
    fun setPeerBidirectionalMute(peerUserId: String, muted: Boolean)
    fun isPeerInboundMuted(peerUserId: String): Boolean
    fun isPeerOutboundMuted(peerUserId: String): Boolean
    fun connectedPeerIds(): Set<String>
    fun shutdown()
}

internal class AndroidVoiceAudioRouter(private val context: Context) : VoiceAudioRouter {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var hasFocus = false
    private var scoActive = false

    @Suppress("DEPRECATION")
    override fun configureForVoiceCall(requestedRoute: VoiceAudioRoute): VoiceAudioRoute {
        val am = audioManager ?: return VoiceAudioRoute.SPEAKER
        runCatching {
            am.mode = AudioManager.MODE_IN_COMMUNICATION
            if (!hasFocus) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build()
                        )
                        .setAcceptsDelayedFocusGain(false)
                        .build()
                    val granted = am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    if (granted) {
                        focusRequest = req
                        hasFocus = true
                    }
                } else {
                    val granted = am.requestAudioFocus(
                        null,
                        AudioManager.STREAM_VOICE_CALL,
                        AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                    ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                    hasFocus = granted
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val devices = runCatching { am.availableCommunicationDevices }.getOrNull().orEmpty()
            val chosenDevice = when (requestedRoute) {
                VoiceAudioRoute.BLUETOOTH -> devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                        it.type == AudioDeviceInfo.TYPE_HEARING_AID
                }
                VoiceAudioRoute.EARPIECE -> devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                VoiceAudioRoute.SPEAKER -> devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                }
            }
            if (chosenDevice != null && runCatching { am.setCommunicationDevice(chosenDevice) }.getOrDefault(false)) {
                return when (chosenDevice.type) {
                    AudioDeviceInfo.TYPE_BLE_HEADSET,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_HEARING_AID -> VoiceAudioRoute.BLUETOOTH
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> VoiceAudioRoute.EARPIECE
                    else -> VoiceAudioRoute.SPEAKER
                }
            }
            val fallbackSpeaker = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            if (fallbackSpeaker != null) {
                runCatching { am.setCommunicationDevice(fallbackSpeaker) }
            }
            return VoiceAudioRoute.SPEAKER
        }

        return runCatching {
            when (requestedRoute) {
                VoiceAudioRoute.BLUETOOTH -> {
                    am.isSpeakerphoneOn = false
                    if (am.isBluetoothScoAvailableOffCall) {
                        am.startBluetoothSco()
                        am.isBluetoothScoOn = true
                        scoActive = true
                        VoiceAudioRoute.BLUETOOTH
                    } else {
                        VoiceAudioRoute.EARPIECE
                    }
                }
                VoiceAudioRoute.EARPIECE -> {
                    if (scoActive) {
                        am.isBluetoothScoOn = false
                        am.stopBluetoothSco()
                        scoActive = false
                    }
                    am.isSpeakerphoneOn = false
                    VoiceAudioRoute.EARPIECE
                }
                VoiceAudioRoute.SPEAKER -> {
                    if (scoActive) {
                        am.isBluetoothScoOn = false
                        am.stopBluetoothSco()
                        scoActive = false
                    }
                    am.isSpeakerphoneOn = true
                    VoiceAudioRoute.SPEAKER
                }
            }
        }.getOrDefault(VoiceAudioRoute.SPEAKER)
    }

    @Suppress("DEPRECATION")
    override fun releaseToNormalAudio() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else if (scoActive) {
                am.isBluetoothScoOn = false
                am.stopBluetoothSco()
                scoActive = false
            }
            am.isSpeakerphoneOn = false
            if (hasFocus) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    focusRequest?.let { am.abandonAudioFocusRequest(it) }
                } else {
                    am.abandonAudioFocus(null)
                }
                focusRequest = null
                hasFocus = false
            }
            am.mode = AudioManager.MODE_NORMAL
        }
    }
}

internal class AndroidWebRtcTransport(private val appContext: Context) : VoiceTransport {
    private companion object {
        private val webrtcInitialized = AtomicBoolean(false)
    }

    private var factory: PeerConnectionFactory? = null
    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null

    private var myUserId: String = ""
    private var iceServers: List<PeerConnection.IceServer> = emptyList()
    private var onSignalOutgoing: ((String, String, JSONObject) -> Unit)? = null
    private var onPeerConnectionChanged: ((String, VoiceConnectionStatus) -> Unit)? = null
    private var onRemoteAudioActivity: ((String, Boolean) -> Unit)? = null

    private val peers = ConcurrentHashMap<String, PeerConnection>()
    private val senders = ConcurrentHashMap<String, RtpSender>()
    private val remoteTracks = ConcurrentHashMap<String, AudioTrack>()
    private val mutedPeers = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var localMicEnabled = false

    override fun initialize(
        myUserId: String,
        iceServers: List<VoiceIceServer>,
        onSignalOutgoing: (targetUserId: String, signalType: String, payload: JSONObject) -> Unit,
        onPeerConnectionChanged: (peerUserId: String, state: VoiceConnectionStatus) -> Unit,
        onRemoteAudioActivity: (peerUserId: String, active: Boolean) -> Unit
    ): Boolean {
        shutdown()
        this.myUserId = myUserId
        this.onSignalOutgoing = onSignalOutgoing
        this.onPeerConnectionChanged = onPeerConnectionChanged
        this.onRemoteAudioActivity = onRemoteAudioActivity
        this.iceServers = iceServers.mapNotNull { srv ->
            if (srv.urls.isEmpty()) null
            else PeerConnection.IceServer.builder(srv.urls).apply {
                if (!srv.username.isNullOrBlank()) setUsername(srv.username)
                if (!srv.credential.isNullOrBlank()) setPassword(srv.credential)
            }.createIceServer()
        }

        val ready = runCatching {
            if (webrtcInitialized.compareAndSet(false, true)) {
                PeerConnectionFactory.initialize(
                    PeerConnectionFactory.InitializationOptions.builder(appContext.applicationContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                )
            }
            val adm = JavaAudioDeviceModule.builder(appContext.applicationContext)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule()
            audioDeviceModule = adm
            val pcf = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .createPeerConnectionFactory()
            factory = pcf
            val src = pcf.createAudioSource(MediaConstraints())
            audioSource = src
            val track = pcf.createAudioTrack("DK_VOICE_LOCAL", src)
            track.setEnabled(localMicEnabled)
            localAudioTrack = track
            true
        }.getOrElse {
            webrtcInitialized.set(false)
            shutdown()
            false
        }
        return ready
    }

    override fun ensurePeerConnection(peerUserId: String, initiateOffer: Boolean) {
        if (peerUserId.isBlank() || peerUserId == myUserId) return
        if (peers.containsKey(peerUserId)) return
        val pc = createPeerConnectionInternal(peerUserId) ?: return
        if (initiateOffer && peerUserId !in mutedPeers) {
            val sdpConstraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            }
            pc.createOffer(object : SimpleSdpObserver() {
                override fun onCreateSuccess(desc: SessionDescription?) {
                    val offer = desc ?: return
                    pc.setLocalDescription(SimpleSdpObserver(), offer)
                    onSignalOutgoing?.invoke(
                        peerUserId,
                        "OFFER",
                        JSONObject()
                            .put("sdp", offer.description)
                            .put("type", offer.type.canonicalForm())
                    )
                }
            }, sdpConstraints)
        }
    }

    private fun createPeerConnectionInternal(peerUserId: String): PeerConnection? {
        val pcf = factory ?: return null
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = pcf.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                val mapped = when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> VoiceConnectionStatus.CONNECTED
                    PeerConnection.IceConnectionState.CHECKING,
                    PeerConnection.IceConnectionState.NEW -> VoiceConnectionStatus.CONNECTING
                    else -> VoiceConnectionStatus.DISCONNECTED
                }
                onPeerConnectionChanged?.invoke(peerUserId, mapped)
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) {
                if (peerUserId !in mutedPeers) {
                    onRemoteAudioActivity?.invoke(peerUserId, receiving)
                }
            }

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidate(candidate: IceCandidate?) {
                candidate ?: return
                if (peerUserId in mutedPeers) return
                onSignalOutgoing?.invoke(
                    peerUserId,
                    "ICE_CANDIDATE",
                    JSONObject()
                        .put("sdpMid", candidate.sdpMid)
                        .put("sdpMLineIndex", candidate.sdpMLineIndex)
                        .put("candidate", candidate.sdp)
                )
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) {
                stream?.audioTracks?.firstOrNull()?.let { track ->
                    remoteTracks[peerUserId] = track
                    track.setEnabled(peerUserId !in mutedPeers)
                }
            }

            override fun onRemoveStream(stream: MediaStream?) {
                remoteTracks.remove(peerUserId)
            }

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() as? AudioTrack ?: return
                remoteTracks[peerUserId] = track
                track.setEnabled(peerUserId !in mutedPeers)
            }

            override fun onDataChannel(dc: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
        }) ?: return null

        peers[peerUserId] = pc
        localAudioTrack?.let { local ->
            val allowedTrack = if (peerUserId in mutedPeers) null else local
            if (allowedTrack != null) {
                runCatching {
                    val sender = pc.addTrack(allowedTrack, listOf("dk_voice_stream"))
                    senders[peerUserId] = sender
                }
            }
        }
        return pc
    }

    override fun removePeerConnection(peerUserId: String) {
        remoteTracks.remove(peerUserId)?.setEnabled(false)
        senders.remove(peerUserId)
        peers.remove(peerUserId)?.close()
        peers.remove(peerUserId)?.dispose()
        onPeerConnectionChanged?.invoke(peerUserId, VoiceConnectionStatus.DISCONNECTED)
        onRemoteAudioActivity?.invoke(peerUserId, false)
    }

    override fun handleIncomingSignal(senderUserId: String, signalType: String, payload: JSONObject) {
        if (senderUserId.isBlank() || senderUserId == myUserId) return
        when (signalType.uppercase()) {
            "BYE" -> removePeerConnection(senderUserId)
            "OFFER" -> {
                if (senderUserId in mutedPeers) return
                val pc = peers[senderUserId] ?: createPeerConnectionInternal(senderUserId) ?: return
                val sdp = payload.optString("sdp")
                if (sdp.isBlank()) return
                pc.setRemoteDescription(
                    SimpleSdpObserver(),
                    SessionDescription(SessionDescription.Type.OFFER, sdp)
                )
                val sdpConstraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        val ans = desc ?: return
                        pc.setLocalDescription(SimpleSdpObserver(), ans)
                        onSignalOutgoing?.invoke(
                            senderUserId,
                            "ANSWER",
                            JSONObject()
                                .put("sdp", ans.description)
                                .put("type", ans.type.canonicalForm())
                        )
                    }
                }, sdpConstraints)
            }
            "ANSWER" -> {
                if (senderUserId in mutedPeers) return
                val pc = peers[senderUserId] ?: return
                val sdp = payload.optString("sdp")
                if (sdp.isBlank()) return
                pc.setRemoteDescription(
                    SimpleSdpObserver(),
                    SessionDescription(SessionDescription.Type.ANSWER, sdp)
                )
            }
            "ICE_CANDIDATE" -> {
                if (senderUserId in mutedPeers) return
                val pc = peers[senderUserId] ?: return
                val sdpMid = payload.optString("sdpMid")
                val mLine = payload.optInt("sdpMLineIndex", 0)
                val cand = payload.optString("candidate")
                if (cand.isNotBlank()) {
                    pc.addIceCandidate(IceCandidate(sdpMid, mLine, cand))
                }
            }
        }
    }

    override fun setLocalMicEnabled(enabled: Boolean) {
        localMicEnabled = enabled
        localAudioTrack?.setEnabled(enabled)
        // Reassert per-peer sender isolation for any pairwise-muted peers
        for (peerId in peers.keys) {
            val sender = senders[peerId] ?: continue
            val targetTrack = if (peerId in mutedPeers) null else localAudioTrack
            runCatching { sender.setTrack(targetTrack, false) }
        }
    }

    override fun setPeerBidirectionalMute(peerUserId: String, muted: Boolean) {
        if (muted) {
            mutedPeers.add(peerUserId)
            remoteTracks[peerUserId]?.setEnabled(false)
            senders[peerUserId]?.let { sender ->
                runCatching { sender.setTrack(null, false) }
            }
            onRemoteAudioActivity?.invoke(peerUserId, false)
        } else {
            mutedPeers.remove(peerUserId)
            remoteTracks[peerUserId]?.setEnabled(true)
            senders[peerUserId]?.let { sender ->
                localAudioTrack?.let { local ->
                    runCatching { sender.setTrack(local, false) }
                }
            }
        }
    }

    override fun isPeerInboundMuted(peerUserId: String): Boolean = peerUserId in mutedPeers

    override fun isPeerOutboundMuted(peerUserId: String): Boolean =
        peerUserId in mutedPeers || !localMicEnabled

    override fun connectedPeerIds(): Set<String> = peers.keys.toSet()

    override fun shutdown() {
        for ((_, track) in remoteTracks) {
            runCatching { track.setEnabled(false) }
        }
        remoteTracks.clear()
        senders.clear()
        for ((_, pc) in peers) {
            runCatching {
                pc.close()
                pc.dispose()
            }
        }
        peers.clear()
        mutedPeers.clear()
        runCatching { localAudioTrack?.setEnabled(false); localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { audioDeviceModule?.release() }
        audioDeviceModule = null
        runCatching { factory?.dispose() }
        factory = null
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}

class TeamVoiceManager(
    private val appContext: Context?,
    private val backendSyncCoordinator: BackendSyncCoordinator,
    private val scope: CoroutineScope,
    private val audioRouter: VoiceAudioRouter? = appContext?.let { AndroidVoiceAudioRouter(it) },
    private val transport: VoiceTransport? = appContext?.let { AndroidWebRtcTransport(it) }
) {
    private val _roomSnapshot = MutableStateFlow<VoiceRoomSnapshot?>(null)
    val roomSnapshot: StateFlow<VoiceRoomSnapshot?> = _roomSnapshot.asStateFlow()

    private val _connectionStatus = MutableStateFlow(VoiceConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<VoiceConnectionStatus> = _connectionStatus.asStateFlow()

    private val _audioRoute = MutableStateFlow(VoiceAudioRoute.SPEAKER)
    val audioRoute: StateFlow<VoiceAudioRoute> = _audioRoute.asStateFlow()

    private val _activeSpeakingUserIds = MutableStateFlow<Set<String>>(emptySet())
    val activeSpeakingUserIds: StateFlow<Set<String>> = _activeSpeakingUserIds.asStateFlow()

    private val _peerConnectionStates = MutableStateFlow<Map<String, VoiceConnectionStatus>>(emptyMap())
    val peerConnectionStates: StateFlow<Map<String, VoiceConnectionStatus>> = _peerConnectionStates.asStateFlow()

    private val _voiceErrorMessage = MutableStateFlow<String?>(null)
    val voiceErrorMessage: StateFlow<String?> = _voiceErrorMessage.asStateFlow()

    @Volatile
    private var activeRoomId: String? = null
    @Volatile
    private var activeUserId: String = ""
    @Volatile
    private var transportInitializedForRoomId: String? = null
    private var pollingJob: Job? = null

    fun isPeerInboundMuted(peerUserId: String): Boolean =
        transport?.isPeerInboundMuted(peerUserId) == true

    fun isPeerOutboundMuted(peerUserId: String): Boolean =
        transport?.isPeerOutboundMuted(peerUserId) == true

    fun connectedPeerIds(): Set<String> = transport?.connectedPeerIds().orEmpty()

    suspend fun joinOrSyncVoiceRoom(
        teamMode: String,
        matchId: String?,
        teamId: String?,
        myUserId: String,
        preferredMicEnabled: Boolean,
        hasRecordPermission: Boolean,
        pvpMatchId: String? = null
    ): Boolean {
        val cleanMode = teamMode.trim().uppercase()
        if (cleanMode != "DUO" && cleanMode != "SQUAD") {
            leaveAndRelease(notifyServer = true)
            return false
        }
        val effectiveMic = preferredMicEnabled && hasRecordPermission
        _connectionStatus.value = VoiceConnectionStatus.CONNECTING
        _voiceErrorMessage.value = null

        val res = backendSyncCoordinator.ensureVoiceRoom(
            matchId = matchId,
            teamId = teamId,
            micEnabled = effectiveMic,
            pvpMatchId = pvpMatchId
        )
        return when (res) {
            is BackendResult.Success -> {
                val room = res.data
                activeRoomId = room.roomId
                activeUserId = myUserId
                _roomSnapshot.value = room

                val resolvedRoute = audioRouter?.configureForVoiceCall(_audioRoute.value) ?: _audioRoute.value
                _audioRoute.value = resolvedRoute

                if (transport != null && transportInitializedForRoomId != room.roomId) {
                    val ok = transport.initialize(
                        myUserId = myUserId,
                        iceServers = room.iceConfig.iceServers,
                        onSignalOutgoing = { targetId, sigType, payload ->
                            scope.launch {
                                backendSyncCoordinator.sendVoiceSignal(
                                    roomId = room.roomId,
                                    targetUserId = targetId,
                                    signalType = sigType,
                                    payload = payload
                                )
                            }
                        },
                        onPeerConnectionChanged = { peerId, st ->
                            _peerConnectionStates.value = _peerConnectionStates.value + (peerId to st)
                        },
                        onRemoteAudioActivity = { peerId, active ->
                            _activeSpeakingUserIds.value = if (active) {
                                _activeSpeakingUserIds.value + peerId
                            } else {
                                _activeSpeakingUserIds.value - peerId
                            }
                        }
                    )
                    if (ok) {
                        transportInitializedForRoomId = room.roomId
                    }
                }

                transport?.setLocalMicEnabled(effectiveMic)
                reconcileRoomSnapshot(room, myUserId, effectiveMic)
                startPollingLoop(room.roomId, myUserId)
                true
            }
            is BackendResult.Error -> {
                _connectionStatus.value = VoiceConnectionStatus.DISCONNECTED
                _voiceErrorMessage.value = res.message
                false
            }
        }
    }

    suspend fun updateMicState(
        desiredMicOn: Boolean,
        hasRecordPermission: Boolean
    ): Boolean {
        val roomId = activeRoomId ?: return false
        val effectiveMic = desiredMicOn && hasRecordPermission
        val targetStatus = if (effectiveMic) VoiceConnectionStatus.CONNECTED else VoiceConnectionStatus.MUTED

        transport?.setLocalMicEnabled(effectiveMic)
        _connectionStatus.value = targetStatus
        if (effectiveMic) {
            _activeSpeakingUserIds.value = _activeSpeakingUserIds.value + activeUserId
        } else {
            _activeSpeakingUserIds.value = _activeSpeakingUserIds.value - activeUserId
        }

        return when (
            val res = backendSyncCoordinator.updateVoiceMicState(
                roomId = roomId,
                micEnabled = effectiveMic,
                connectionStatus = targetStatus,
                isSpeaking = effectiveMic,
                audioRoute = _audioRoute.value
            )
        ) {
            is BackendResult.Success -> {
                reconcileRoomSnapshot(res.data, activeUserId, effectiveMic)
                true
            }
            is BackendResult.Error -> {
                _voiceErrorMessage.value = res.message
                false
            }
        }
    }

    suspend fun setPairwiseMute(peerUserId: String, muted: Boolean): Boolean {
        val roomId = activeRoomId ?: return false
        transport?.setPeerBidirectionalMute(peerUserId, muted)
        val optimistic = _roomSnapshot.value
        if (optimistic != null) {
            _roomSnapshot.value = optimistic.copy(
                participants = optimistic.participants.map { p ->
                    if (p.userId == peerUserId) {
                        p.copy(
                            pairwiseMuted = muted,
                            pairwiseMutedByUserId = if (muted) activeUserId else null,
                            isSpeaking = if (muted) false else p.isSpeaking
                        )
                    } else p
                }
            )
        }
        return when (val res = backendSyncCoordinator.setVoicePairwiseMute(roomId, peerUserId, muted)) {
            is BackendResult.Success -> {
                res.data.voiceRoom?.let { reconcileRoomSnapshot(it, activeUserId, isLocalMicActive()) }
                true
            }
            is BackendResult.Error -> {
                _voiceErrorMessage.value = res.message
                false
            }
        }
    }

    suspend fun setAudioRoute(route: VoiceAudioRoute): VoiceAudioRoute {
        val applied = audioRouter?.configureForVoiceCall(route) ?: route
        _audioRoute.value = applied
        val roomId = activeRoomId
        if (!roomId.isNullOrBlank()) {
            val micOn = isLocalMicActive()
            val status = if (micOn) VoiceConnectionStatus.CONNECTED else VoiceConnectionStatus.MUTED
            when (
                val res = backendSyncCoordinator.updateVoiceMicState(
                    roomId = roomId,
                    micEnabled = micOn,
                    connectionStatus = status,
                    isSpeaking = micOn,
                    audioRoute = applied
                )
            ) {
                is BackendResult.Success -> reconcileRoomSnapshot(res.data, activeUserId, micOn)
                is BackendResult.Error -> _voiceErrorMessage.value = res.message
            }
        }
        return applied
    }

    suspend fun pollOnceNow() {
        val roomId = activeRoomId ?: return
        val uid = activeUserId
        when (val sigRes = backendSyncCoordinator.pollVoiceSignals(roomId)) {
            is BackendResult.Success -> {
                for (sig in sigRes.data) {
                    val payload = runCatching { JSONObject(sig.payloadJson) }.getOrDefault(JSONObject())
                    if (sig.signalType.equals("MUTE_SYNC", ignoreCase = true)) {
                        val muted = payload.optBoolean("muted", true)
                        transport?.setPeerBidirectionalMute(sig.senderUserId, muted)
                    } else {
                        transport?.handleIncomingSignal(sig.senderUserId, sig.signalType, payload)
                    }
                }
            }
            is BackendResult.Error -> Unit
        }

        when (val roomRes = backendSyncCoordinator.fetchVoiceRoom(roomId)) {
            is BackendResult.Success -> reconcileRoomSnapshot(roomRes.data, uid, isLocalMicActive())
            is BackendResult.Error -> Unit
        }
    }

    fun leaveAndRelease(notifyServer: Boolean = true) {
        pollingJob?.cancel()
        pollingJob = null
        val roomId = activeRoomId
        val peersToBye = transport?.connectedPeerIds().orEmpty()
        activeRoomId = null
        transportInitializedForRoomId = null
        transport?.shutdown()
        audioRouter?.releaseToNormalAudio()
        _roomSnapshot.value = null
        _connectionStatus.value = VoiceConnectionStatus.DISCONNECTED
        _activeSpeakingUserIds.value = emptySet()
        _peerConnectionStates.value = emptyMap()
        _voiceErrorMessage.value = null

        if (notifyServer && !roomId.isNullOrBlank() && backendSyncCoordinator.sessionManager.current.isSignedIn) {
            scope.launch {
                for (peerId in peersToBye) {
                    backendSyncCoordinator.sendVoiceSignal(roomId, peerId, "BYE", JSONObject())
                }
                backendSyncCoordinator.leaveVoiceRoom(roomId)
            }
        }
    }

    private fun isLocalMicActive(): Boolean {
        val uid = activeUserId
        return _roomSnapshot.value?.participants?.firstOrNull { it.userId == uid }?.micEnabled == true
    }

    private fun startPollingLoop(roomId: String, myUserId: String) {
        pollingJob?.cancel()
        pollingJob = scope.launch {
            while (isActive && activeRoomId == roomId && activeUserId == myUserId) {
                pollOnceNow()
                delay(2000L)
            }
        }
    }

    private fun reconcileRoomSnapshot(
        room: VoiceRoomSnapshot,
        myUserId: String,
        localMicActive: Boolean
    ) {
        _roomSnapshot.value = room
        val me = room.participants.firstOrNull { it.userId == myUserId }
        _connectionStatus.value = when {
            me == null -> VoiceConnectionStatus.CONNECTED
            me.micEnabled -> VoiceConnectionStatus.CONNECTED
            else -> VoiceConnectionStatus.MUTED
        }

        val activePeers = room.participants.filter { it.userId != myUserId }.map { it.userId }.toSet()
        val previouslyConnected = transport?.connectedPeerIds().orEmpty()
        for (stale in previouslyConnected - activePeers) {
            transport?.removePeerConnection(stale)
        }
        for (peer in room.participants) {
            if (peer.userId == myUserId) continue
            transport?.ensurePeerConnection(
                peerUserId = peer.userId,
                initiateOffer = myUserId < peer.userId
            )
            transport?.setPeerBidirectionalMute(peer.userId, peer.pairwiseMuted)
        }

        val speaking = mutableSetOf<String>()
        if (localMicActive && myUserId.isNotBlank()) {
            speaking += myUserId
        }
        for (p in room.participants) {
            if (p.userId != myUserId && p.isSpeaking && p.micEnabled && !p.pairwiseMuted) {
                speaking += p.userId
            }
        }
        _activeSpeakingUserIds.value = speaking
    }
}
