package com.truegallery.app.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.FileInputStream
import java.nio.channels.FileChannel

/** A model bundled in the APK. Everything runs on this phone's CPU. */
class Onnx(context: Context, asset: String) : AutoCloseable {
    val env: OrtEnvironment = OrtEnvironment.getEnvironment()

    private val session: OrtSession = context.assets.openFd("models/$asset").use { fd ->
        FileInputStream(fd.fileDescriptor).use { stream ->
            val model = stream.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
            OrtSession.SessionOptions().use { options ->
                // Leave cores free so the gallery stays smooth while a scan is running.
                val cores = Runtime.getRuntime().availableProcessors()
                options.setIntraOpNumThreads((cores / 2).coerceIn(1, 4))
                env.createSession(model, options)
            }
        }
    }

    fun <T> run(inputs: Map<String, OnnxTensor>, read: (OrtSession.Result) -> T): T =
        session.run(inputs).use(read)

    override fun close() = session.close()
}

fun OrtSession.Result.floats(name: String): FloatArray {
    val buffer = (get(name).get() as OnnxTensor).floatBuffer
    return FloatArray(buffer.remaining()).also { buffer.get(it) }
}
