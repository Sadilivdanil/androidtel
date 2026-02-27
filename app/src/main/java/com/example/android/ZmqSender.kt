package com.example.android

import org.zeromq.ZMQ
import java.util.concurrent.Executors

class ZmqSender(
    private val serverAddress: String,
    private val serverPort: Int
) {
    private val executor = Executors.newSingleThreadExecutor()
    private var socket: ZMQ.Socket? = null

    fun start() {
        executor.submit {
            try {
                val context = ZMQ.context(1)
                socket = context.socket(ZMQ.REQ)
                socket!!.connect("tcp://$serverAddress:$serverPort")

                while (true) {
                    Thread.sleep(100)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun sendLocation(lat: Double, lon: Double, alt: Double) {
        executor.submit {
            try {
                // Отправляем просто строку с числами
                val data = "$lat $lon $alt"
                socket?.send(data.toByteArray(), 0)
                socket?.recv(0)
            } catch (e: Exception) { }
        }
    }

    fun stop() {
        socket?.close()
        executor.shutdownNow()
    }
}