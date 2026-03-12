package com.example.android

import android.util.Log
import org.zeromq.ZMQ
import java.util.concurrent.Executors

class ZmqSender(
    private val serverAddress: String,
    private val serverPort: Int
) {
    private val executor = Executors.newSingleThreadExecutor()
    private var socket: ZMQ.Socket? = null
    private var context: ZMQ.Context? = null
    private val TAG = "ZmqSender"

    fun start() {
        executor.submit {
            try {
                context = ZMQ.context(1)
                socket = context!!.socket(ZMQ.REQ)
                socket!!.connect("tcp://$serverAddress:$serverPort")
                Log.d(TAG, "Connected to $serverAddress:$serverPort")
            } catch (e: Exception) {
                Log.e(TAG, "Connection error: ${e.message}")
            }
        }
    }

    fun sendData(data: String) {
        executor.submit {
            try {
                Log.d(TAG, "SENDING: $data")
                socket?.send(data.toByteArray(), 0)
                socket?.recv(0)
            } catch (e: Exception) {
                Log.e(TAG, "Send error: ${e.message}")
            }
        }
    }

    fun stop() {
        executor.shutdownNow()
    }
}