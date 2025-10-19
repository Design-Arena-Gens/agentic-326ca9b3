package com.bostondynamics.rccar

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

private const val TAG = "RC_CAR"
private const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"
private const val HC05_NAME_PREFIX = "HC-05"
private const val MAX_RECONNECT_ATTEMPTS = 3
private const val RECONNECT_DELAY_MS = 5000L

data class RcCarUiState(
    val isConnected: Boolean = false,
    val isConnecting: Boolean = false,
    val lastCommand: String = "",
    val statusMessage: String = "Disconnected",
    val commandHistory: List<String> = emptyList(),
    val errorMessage: String? = null,
    val permissionsGranted: Boolean = false
)

class RcCarViewModel : ViewModel() {
    
    private val _uiState = MutableStateFlow(RcCarUiState())
    val uiState: StateFlow<RcCarUiState> = _uiState.asStateFlow()
    
    private var bluetoothSocket: BluetoothSocket? = null
    private var reconnectJob: Job? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    
    fun initialize(context: Context) {
        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = bluetoothManager?.adapter
    }
    
    fun onPermissionsGranted() {
        _uiState.update { it.copy(permissionsGranted = true) }
    }
    
    @SuppressLint("MissingPermission")
    fun connectToDevice(context: Context) {
        if (_uiState.value.isConnecting) return
        
        viewModelScope.launch(Dispatchers.IO) {
            try {
                _uiState.update { 
                    it.copy(
                        isConnecting = true, 
                        statusMessage = "Connecting...",
                        errorMessage = null
                    ) 
                }
                
                val adapter = bluetoothAdapter
                if (adapter == null || !adapter.isEnabled) {
                    _uiState.update { 
                        it.copy(
                            isConnecting = false,
                            statusMessage = "Bluetooth is disabled",
                            errorMessage = "Please enable Bluetooth"
                        ) 
                    }
                    return@launch
                }
                
                val device = findHC05Device(adapter)
                if (device == null) {
                    _uiState.update { 
                        it.copy(
                            isConnecting = false,
                            statusMessage = "HC-05 not found",
                            errorMessage = "Please pair with HC-05 in Bluetooth settings"
                        ) 
                    }
                    return@launch
                }
                
                val socket = device.createRfcommSocketToServiceRecord(UUID.fromString(SPP_UUID))
                bluetoothSocket = socket
                
                adapter.cancelDiscovery()
                
                socket.connect()
                
                Log.d(TAG, "Connected to HC-05")
                
                _uiState.update { 
                    it.copy(
                        isConnected = true,
                        isConnecting = false,
                        statusMessage = "Connected to HC-05",
                        errorMessage = null
                    ) 
                }
                
            } catch (e: IOException) {
                Log.e(TAG, "Connection failed", e)
                closeSocket()
                _uiState.update { 
                    it.copy(
                        isConnected = false,
                        isConnecting = false,
                        statusMessage = "Connection failed",
                        errorMessage = "Failed to connect: ${e.message}"
                    ) 
                }
            } catch (e: SecurityException) {
                Log.e(TAG, "Security exception", e)
                _uiState.update { 
                    it.copy(
                        isConnecting = false,
                        statusMessage = "Permission denied",
                        errorMessage = "Bluetooth permissions required"
                    ) 
                }
            }
        }
    }
    
    @SuppressLint("MissingPermission")
    private fun findHC05Device(adapter: BluetoothAdapter): BluetoothDevice? {
        return adapter.bondedDevices?.firstOrNull { device ->
            device.name?.contains(HC05_NAME_PREFIX, ignoreCase = true) == true
        }
    }
    
    fun disconnect() {
        viewModelScope.launch(Dispatchers.IO) {
            sendCommand('S')
            closeSocket()
            _uiState.update { 
                it.copy(
                    isConnected = false,
                    statusMessage = "Disconnected",
                    lastCommand = "Stop"
                ) 
            }
        }
    }
    
    fun sendCommand(command: Char) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val socket = bluetoothSocket
                if (socket == null || !socket.isConnected) {
                    _uiState.update { 
                        it.copy(
                            errorMessage = "Not connected to device"
                        ) 
                    }
                    return@launch
                }
                
                socket.outputStream.write(command.code)
                socket.outputStream.flush()
                
                val commandName = getCommandName(command)
                Log.d(TAG, "Sent command: $command ($commandName)")
                
                val newHistory = (_uiState.value.commandHistory + commandName).takeLast(10)
                
                _uiState.update { 
                    it.copy(
                        lastCommand = commandName,
                        commandHistory = newHistory,
                        errorMessage = null
                    ) 
                }
                
            } catch (e: IOException) {
                Log.e(TAG, "Failed to send command", e)
                _uiState.update { 
                    it.copy(
                        errorMessage = "Failed to send command"
                    ) 
                }
                closeSocket()
                _uiState.update { 
                    it.copy(
                        isConnected = false,
                        statusMessage = "Connection lost"
                    ) 
                }
                startAutoReconnect()
            }
        }
    }
    
    private fun getCommandName(command: Char): String {
        return when (command) {
            'F' -> "Forward"
            'B' -> "Backward"
            'L' -> "Left"
            'R' -> "Right"
            'S' -> "Stop"
            else -> "Unknown"
        }
    }
    
    fun emergencyStop() {
        viewModelScope.launch(Dispatchers.IO) {
            repeat(3) {
                sendCommand('S')
                delay(50)
            }
        }
    }
    
    private fun startAutoReconnect() {
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch(Dispatchers.IO) {
            repeat(MAX_RECONNECT_ATTEMPTS) { attempt ->
                delay(RECONNECT_DELAY_MS)
                Log.d(TAG, "Auto-reconnect attempt ${attempt + 1}/$MAX_RECONNECT_ATTEMPTS")
                
                if (_uiState.value.isConnected) {
                    return@launch
                }
                
                try {
                    val adapter = bluetoothAdapter
                    if (adapter != null && adapter.isEnabled) {
                        val device = findHC05Device(adapter)
                        if (device != null) {
                            @SuppressLint("MissingPermission")
                            val socket = device.createRfcommSocketToServiceRecord(UUID.fromString(SPP_UUID))
                            bluetoothSocket = socket
                            socket.connect()
                            
                            _uiState.update { 
                                it.copy(
                                    isConnected = true,
                                    statusMessage = "Reconnected to HC-05",
                                    errorMessage = null
                                ) 
                            }
                            return@launch
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Reconnect attempt failed", e)
                }
            }
            
            _uiState.update { 
                it.copy(
                    errorMessage = "Auto-reconnect failed"
                ) 
            }
        }
    }
    
    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
    
    private fun closeSocket() {
        try {
            bluetoothSocket?.close()
        } catch (e: IOException) {
            Log.e(TAG, "Error closing socket", e)
        }
        bluetoothSocket = null
    }
    
    override fun onCleared() {
        super.onCleared()
        reconnectJob?.cancel()
        viewModelScope.launch(Dispatchers.IO) {
            sendCommand('S')
            closeSocket()
        }
    }
}
