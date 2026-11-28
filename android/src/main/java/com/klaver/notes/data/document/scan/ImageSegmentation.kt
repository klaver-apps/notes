/*
 * Copyright 2025-2026 The FairScan authors
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 * This program is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for
 * more details.
 * You should have received a copy of the GNU General Public License along with
 * this program. If not, see <https://www.gnu.org/licenses/>.
 */
package com.klaver.notes.data.document.scan

// Taken from FairScan v2.4.0 (commit 1f0fce5), `app/…/domain/ImageSegmentation.kt`. Adapted by
// Notes: the model is loaded at its first use ([PageSegmenter]), the logger of FairScan is
// android.util.Log (nothing of the image in it).

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Bitmap.createBitmap
import android.graphics.Color
import android.os.SystemClock
import android.util.Log
import com.klaver.notes.scancore.ProbabilityMask
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.fairscan.imageprocessing.ImageSize
import org.fairscan.imageprocessing.Mask
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import org.tensorflow.lite.support.common.ops.NormalizeOp
import org.tensorflow.lite.support.image.ImageProcessor
import org.tensorflow.lite.support.image.TensorImage
import org.tensorflow.lite.support.image.ops.ResizeOp

class ImageSegmentationService(private val context: Context) : PageSegmenter {

    companion object {
        private const val TAG = "ImageSegmentation"
        const val MODEL = "fairscan-segmentation-model.tflite"
    }

    private var interpreter: Interpreter? = null
    private val inferenceLock = Mutex()

    private fun initialize(): Interpreter =
        interpreter
            ?: try {
                val litertBuffer = FileUtil.loadMappedFile(context, MODEL)
                Log.i(TAG, "Loaded LiteRT model")
                val options = Interpreter.Options().apply { numThreads = 2 }
                Interpreter(litertBuffer, options).also { interpreter = it }
            } catch (e: Exception) {
                // That should not happen: the model is in the APK (downloadScanAssets)
                throw IllegalStateException("Failed to load LiteRT model", e)
            }

    private fun runSegmentation(interpreter: Interpreter, bitmap: Bitmap): SegmentationResult {
        val startTime = SystemClock.uptimeMillis()

        val (_, h, w, _) = interpreter.getOutputTensor(0).shape()
        val imageProcessor =
            ImageProcessor.Builder()
                .add(ResizeOp(h, w, ResizeOp.ResizeMethod.BILINEAR))
                .add(NormalizeOp(127.5f, 127.5f))
                .build()
        val tensorImage = TensorImage(DataType.FLOAT32)
        tensorImage.load(bitmap)
        val processedImage = imageProcessor.process(tensorImage)
        val segmentResult = segment(interpreter, processedImage)

        val inferenceTime = SystemClock.uptimeMillis() - startTime
        return SegmentationResult(segmentResult, inferenceTime)
    }

    suspend fun runSegmentationAndReturn(bitmap: Bitmap): SegmentationResult =
        inferenceLock.withLock {
            runSegmentation(initialize(), bitmap)
        }

    override suspend fun segment(image: Bitmap): Mask = runSegmentationAndReturn(image).segmentation

    private fun segment(interpreter: Interpreter, tensorImage: TensorImage): Segmentation {
        val (_, h, w, _) = interpreter.getOutputTensor(0).shape()
        val outputBuffer = ByteBuffer.allocateDirect(4 * h * w)
        outputBuffer.order(ByteOrder.nativeOrder())
        outputBuffer.rewind()
        interpreter.run(tensorImage.tensorBuffer.buffer, outputBuffer)
        outputBuffer.rewind()
        return Segmentation(outputToArray(outputBuffer, w, h), w, h)
    }

    private fun outputToArray(outputBuffer: ByteBuffer, width: Int, height: Int): FloatArray {
        outputBuffer.rewind()
        val maskFloats = FloatArray(width * height)
        outputBuffer.asFloatBuffer()[maskFloats]
        for (i in maskFloats.indices) {
            maskFloats[i] = maskFloats[i].coerceIn(0f, 1f)
        }
        return maskFloats
    }

    data class Segmentation(
        private val probmap: FloatArray,
        override val width: Int,
        override val height: Int,
    ) : ProbabilityMask {
        fun get(x: Int, y: Int): Float = probmap[y * width + x]

        override fun probabilities(): Mat =
            Mat(height, width, CvType.CV_32FC1).also { it.put(0, 0, probmap) }

        fun toBinaryMask(): Bitmap {
            val bmp = createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(width * height)
            for (i in probmap.indices) {
                val v = (probmap[i].coerceIn(0f, 1f) * 255f).toInt()
                pixels[i] = Color.rgb(v, v, v)
            }
            bmp.setPixels(pixels, 0, width, 0, 0, width, height)
            return bmp
        }

        override fun toMat(): Mat {
            val threshold = 0.5f

            val mask = Mat(height, width, CvType.CV_8UC1)
            val data = ByteArray(width * height)

            for (i in probmap.indices) {
                data[i] = if (probmap[i] >= threshold) 255.toByte() else 0.toByte()
            }

            mask.put(0, 0, data)
            return mask
        }

        fun maskSize() = ImageSize(width, height)

        override fun equals(other: Any?): Boolean =
            other is Segmentation &&
                width == other.width &&
                height == other.height &&
                probmap.contentEquals(other.probmap)

        override fun hashCode(): Int = 31 * (31 * width + height) + probmap.contentHashCode()
    }

    data class SegmentationResult(val segmentation: Segmentation, val inferenceTime: Long)
}
