package com.example.android

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.zeromq.SocketType
import org.zeromq.ZContext
import org.zeromq.ZMQ

class SocketsActivity : AppCompatActivity() {
    private val logTag = "SOCKETS_TAG"
    private lateinit var tvSockets: TextView
    private lateinit var btnSendToServer: Button
    private lateinit var handler: Handler

    companion object {
        private const val SERVER_IP = "192.168.56.1"
        private const val SERVER_PORT = "5566"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_socket)

        tvSockets = findViewById(R.id.tvSockets)
        btnSendToServer = findViewById(R.id.btnSendToServer)
        handler = Handler(Looper.getMainLooper())

        setupButtonListener()
    }

    private fun setupButtonListener() {
        btnSendToServer.setOnClickListener {
            sendToPythonServer()
        }
    }

    private fun sendToPythonServer() {
        Thread {
            try {
                updateUi("1. Подключение к серверу...")

                val context = ZMQ.context(1)
                val socket = ZContext().createSocket(SocketType.REQ)

                val serverAddress = "tcp://$SERVER_IP:$SERVER_PORT"
                updateUi("2. Адрес: $serverAddress")

                socket.connect(serverAddress)
                updateUi("3. Подключено")

                val message = "Hello from Android!"
                socket.send(message.toByteArray(ZMQ.CHARSET), 0)
                updateUi("4. Отправлено: $message")

                val reply = socket.recv(0)
                val replyStr = String(reply, ZMQ.CHARSET)
                updateUi("5. Ответ: $replyStr")

                socket.close()
                context.close()
                updateUi("6. Закрыто")

            } catch (e: Exception) {
                updateUi("Ошибка: ${e.message}")
                Log.e(logTag, "Error", e)
            }
        }.start()
    }

    private fun updateUi(message: String) {
        handler.post {
            tvSockets.text = "$message\n${tvSockets.text}"
        }
    }
}