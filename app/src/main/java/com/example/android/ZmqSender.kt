package com.example.android

import android.util.Log
import org.zeromq.ZMQ

class ZmqSender(
    private val serverAddress: String,
    private val serverPort: Int
) {
    private var socket: ZMQ.Socket? = null
    private var context: ZMQ.Context? = null
    private val TAG = "ZmqSender"

    fun start() {
        try {
            context = ZMQ.context(1)
            socket = context!!.socket(ZMQ.REQ)

            socket!!.reqRelaxed = true
            socket!!.reqCorrelate = true

            socket!!.connect("tcp://$serverAddress:$serverPort")
            Log.d(TAG, "Connected to $serverAddress:$serverPort")
        } catch (e: Exception) {
            Log.e(TAG, "Connection error: ${e.message}")
        }
    }

    fun sendData(data: String) {
        try {
            socket?.send(data.toByteArray(), 0)
            val reply = socket?.recv(ZMQ.DONTWAIT)
            if (reply != null) {
                Log.d(TAG, "Received reply: ${String(reply)}")
            } else {
                Log.d(TAG, "No immediate reply")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Send error: ${e.message}")
        }
    }

    fun stop() {
        try {
            socket?.close()
            context?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Stop error: ${e.message}")
        }
    }
}