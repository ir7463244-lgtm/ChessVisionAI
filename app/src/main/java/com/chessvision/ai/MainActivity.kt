package com.chessvision.ai

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.chessvision.ai.databinding.ActivityMainBinding
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var imageCapture: ImageCapture
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val engine = ChessEngine()
    private var editing = false
    private var selectedMove: Move? = null

    private val cameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else {
            binding.resultText.text = "A câmera é necessária para escanear o tabuleiro."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.boardView.engine = engine

        binding.editButton.setOnClickListener { toggleEditor() }
        binding.resetButton.setOnClickListener {
            engine.reset()
            selectedMove = null
            binding.boardView.selectedRow = -1
            binding.boardView.selectedCol = -1
            binding.boardView.targetRow = -1
            binding.boardView.targetCol = -1
            binding.boardView.invalidate()
            binding.resultText.text = "Posição inicial restaurada."
        }
        binding.bestMoveButton.setOnClickListener { findBestMove() }
        binding.scanButton.setOnClickListener { captureBoard() }
        binding.boardView.onSquareTapped = ::editSquare

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) startCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        val cameraProviderFuture = androidx.camera.lifecycle.ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val provider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = binding.cameraPreview.surfaceProvider
            }
            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()
            provider.unbindAll()
            provider.bindToLifecycle(
                this as LifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture
            )
        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureBoard() {
        if (!::imageCapture.isInitialized) return
        binding.scanButton.isEnabled = false
        binding.resultText.text = "Analisando casas..."
        imageCapture.takePicture(cameraExecutor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: androidx.camera.core.ImageProxy) {
                val bitmap = image.toBitmap()
                image.close()
                val squareValues = analyzeSquares(bitmap)
                runOnUiThread {
                    applyCameraRecognition(squareValues)
                    binding.boardView.invalidate()
                    binding.scanButton.isEnabled = true
                }
            }

            override fun onError(exception: ImageCaptureException) {
                runOnUiThread {
                    binding.scanButton.isEnabled = true
                    binding.resultText.text = "Falha ao capturar: ${exception.message}"
                }
            }
        })
    }

    private fun analyzeSquares(bitmap: Bitmap): BooleanArray {
        val squareSize = minOf(bitmap.width, bitmap.height)
        val left = (bitmap.width - squareSize) / 2
        val top = (bitmap.height - squareSize) / 2
        val cropped = Bitmap.createBitmap(bitmap, left, top, squareSize, squareSize)
        val cell = squareSize / 8
        val scores = DoubleArray(64)
        val occupied = BooleanArray(64)
        for (r in 0 until 8) for (c in 0 until 8) {
            var energy = 0.0
            var count = 0
            val x0 = c * cell
            val y0 = r * cell
            for (y in y0 + cell / 4 until y0 + 3 * cell / 4 step 3) {
                for (x in x0 + cell / 4 until x0 + 3 * cell / 4 step 3) {
                    val px = cropped.getPixel(x.coerceIn(0, squareSize - 1), y.coerceIn(0, squareSize - 1))
                    val red = (px shr 16) and 0xff
                    val green = (px shr 8) and 0xff
                    val blue = px and 0xff
                    val luma = (red * 299 + green * 587 + blue * 114) / 1000
                    if (x > x0 && y > y0) {
                        val prev = cropped.getPixel(x - 3, y)
                        val pl = ((prev shr 16 and 0xff) * 299 + (prev shr 8 and 0xff) * 587 + (prev and 0xff) * 114) / 1000
                        energy += abs(luma - pl)
                    }
                    count++
                }
            }
            scores[r * 8 + c] = if (count > 0) energy / count else 0.0
        }
        val sorted = scores.sorted()
        val threshold = sorted[(sorted.size * 0.45).toInt()]
        for (i in scores.indices) occupied[i] = scores[i] > threshold
        cropped.recycle()
        return occupied
    }

    private fun applyCameraRecognition(occupied: BooleanArray) {
        val changed = mutableListOf<Int>()
        for (r in 0 until 8) for (c in 0 until 8) {
            val previouslyOccupied = engine.board[r][c] != null
            if (previouslyOccupied != occupied[r * 8 + c]) changed += r * 8 + c
        }

        if (changed.size == 2) {
            val empties = changed.filter { engine.board[it / 8][it % 8] != null && !occupied[it] }
            val filled = changed.filter { engine.board[it / 8][it % 8] == null && occupied[it] }
            if (empties.size == 1 && filled.size == 1) {
                val fromIndex = empties.single()
                val toIndex = filled.single()
                val matching = engine.legalMoves().filter {
                    it.fromRow * 8 + it.fromCol == fromIndex && it.toRow * 8 + it.toCol == toIndex
                }
                if (matching.isNotEmpty()) {
                    engine.applyMove(matching.first())
                    binding.resultText.text =
                        "Movimento reconhecido: ${matching.first().notation()}. Confirme a jogada."
                    toggleEditor(false)
                    return
                }
            }
        }

        val count = occupied.count { it }
        binding.resultText.text =
            "Visão: $count casas ocupadas. O tipo das peças foi mantido; ajuste no editor."
        toggleEditor(true)
    }

    private fun findBestMove() {
        binding.bestMoveButton.isEnabled = false
        binding.resultText.text = "Calculando melhor jogada..."
        Thread {
            val move = engine.bestMove(3)
            runOnUiThread {
                binding.bestMoveButton.isEnabled = true
                if (move == null) {
                    binding.resultText.text = "Não há jogada legal nesta posição."
                } else {
                    val piece = engine.board[move.fromRow][move.fromCol]
                    selectedMove = move
                    binding.boardView.selectedRow = move.fromRow
                    binding.boardView.selectedCol = move.fromCol
                    binding.boardView.targetRow = move.toRow
                    binding.boardView.targetCol = move.toCol
                    binding.boardView.invalidate()
                    val name = pieceName(piece?.type)
                    binding.resultText.text =
                        "Melhor jogada: $name ${move.notation().uppercase()} (movimento completo offline)"
                }
            }
        }.start()
    }

    private fun toggleEditor(force: Boolean? = null) {
        editing = force ?: !editing
        binding.cameraPreview.visibility = if (editing) View.GONE else View.VISIBLE
        binding.cameraGuide.visibility = if (editing) View.GONE else View.VISIBLE
        binding.boardView.visibility = if (editing) View.VISIBLE else View.GONE
        binding.editButton.text = if (editing) "Voltar à câmera" else "Editar tabuleiro"
        binding.scanButton.visibility = if (editing) View.GONE else View.VISIBLE
        binding.resetButton.visibility = if (editing) View.VISIBLE else View.VISIBLE
        if (editing) binding.resultText.text = "Toque em uma casa para escolher a peça."
    }

    private fun editSquare(row: Int, col: Int) {
        val choices = arrayOf(
            "Vazio",
            "Peão branco", "Cavalo branco", "Bispo branco", "Torre branca", "Dama branca", "Rei branco",
            "Peão preto", "Cavalo preto", "Bispo preto", "Torre preta", "Dama preta", "Rei preto"
        )
        AlertDialog.Builder(this)
            .setTitle("${('a'.code + col).toChar()}${8 - row}")
            .setItems(choices) { _, index ->
                engine.board[row][col] = when (index) {
                    1 -> Piece('p', true)
                    2 -> Piece('n', true)
                    3 -> Piece('b', true)
                    4 -> Piece('r', true)
                    5 -> Piece('q', true)
                    6 -> Piece('k', true)
                    7 -> Piece('p', false)
                    8 -> Piece('n', false)
                    9 -> Piece('b', false)
                    10 -> Piece('r', false)
                    11 -> Piece('q', false)
                    12 -> Piece('k', false)
                    else -> null
                }
                binding.boardView.invalidate()
            }
            .show()
    }

    private fun pieceName(type: Char?): String = when (type) {
        'p' -> "Peão"
        'n' -> "Cavalo"
        'b' -> "Bispo"
        'r' -> "Torre"
        'q' -> "Dama"
        'k' -> "Rei"
        else -> "Peça"
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
