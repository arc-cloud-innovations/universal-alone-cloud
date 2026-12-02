package com.alone.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FileEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
    val extension: String,
    val formattedSize: String,
    val formattedDate: String
)

class AloneFileManager(private val context: Context) {

    companion object {
        private const val TAG = "AloneFileManager"
        const val DEFAULT_ROOT_DIR = "ALONE"

        @Volatile
        private var instance: AloneFileManager? = null

        fun get(context: Context): AloneFileManager {
            return instance ?: synchronized(this) {
                instance ?: AloneFileManager(context.applicationContext).also { instance = it }
            }
        }
    }

    /**
     * Intelligently resolves the target directory.
     * Supports standard Android directories like Downloads, Documents, DCIM, Pictures,
     * external storage root, and the default ALONE directory.
     */
    fun resolveTargetFolder(folderName: String?): File {
        val clean = folderName?.trim()?.trim('/', '\\')?.lowercase(Locale.getDefault()) ?: ""
        val externalStorage = Environment.getExternalStorageDirectory()

        val resolved = when {
            clean.isBlank() || clean == "alone" || clean == "root" -> getRootDirectory()
            clean == "download" || clean == "downloads" || clean.contains("download") ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            clean == "document" || clean == "documents" || clean == "docs" || clean.contains("document") ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            clean == "dcim" || clean == "camera" || clean.contains("dcim") ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
            clean == "pictures" || clean == "photos" || clean == "images" || clean.contains("picture") ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            clean == "movies" || clean == "videos" || clean.contains("movie") || clean.contains("video") ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            clean == "music" || clean == "audio" || clean.contains("music") ->
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
            clean == "storage" || clean == "sdcard" || clean == "phone" || clean == "mobile" ->
                externalStorage
            folderName?.startsWith("/") == true ->
                File(folderName)
            else -> {
                // Check if a direct folder exists on external storage (e.g. /sdcard/Downloads or custom)
                val directFolder = File(externalStorage, folderName ?: clean)
                if (directFolder.exists()) {
                    directFolder
                } else {
                    File(getRootDirectory(), folderName ?: clean)
                }
            }
        }

        if (!resolved.exists()) {
            try {
                resolved.mkdirs()
            } catch (e: Exception) {
                Log.w(TAG, "Could not mkdirs on ${resolved.absolutePath}: ${e.message}")
            }
        }
        return resolved
    }

    /**
     * Resolves the primary root directory for ALONE.
     * Uses /sdcard/ALONE if accessible, otherwise falls back to external files dir.
     */
    fun getRootDirectory(): File {
        val externalStorage = Environment.getExternalStorageDirectory()
        val aloneDir = File(externalStorage, DEFAULT_ROOT_DIR)

        if (!aloneDir.exists()) {
            try {
                aloneDir.mkdirs()
            } catch (e: Exception) {
                Log.w(TAG, "Cannot create root on external storage directly: ${e.message}")
            }
        }

        if (aloneDir.exists() && aloneDir.canWrite()) {
            return aloneDir
        }

        // Fallback to app external files dir
        val fallback = context.getExternalFilesDir(DEFAULT_ROOT_DIR) ?: File(context.filesDir, DEFAULT_ROOT_DIR)
        if (!fallback.exists()) {
            fallback.mkdirs()
        }
        return fallback
    }

    /**
     * Create a new folder inside the target directory (e.g. Downloads, Documents, or ALONE root).
     */
    fun createFolder(folderName: String, parentDir: File? = null): Result<File> {
        return try {
            val cleanName = folderName.trim().trim('/', '\\')
            if (cleanName.isBlank()) {
                return Result.failure(IllegalArgumentException("Folder name cannot be empty"))
            }

            val parent = parentDir ?: if (cleanName.contains("/")) {
                val parts = cleanName.split("/", limit = 2)
                resolveTargetFolder(parts[0])
            } else {
                getRootDirectory()
            }
            val leafName = if (cleanName.contains("/")) cleanName.substringAfterLast("/") else cleanName
            val targetDir = File(parent, leafName)

            if (!targetDir.exists()) {
                val created = targetDir.mkdirs()
                if (!created && !targetDir.exists()) {
                    return Result.failure(Exception("Failed to create folder at: ${targetDir.absolutePath}"))
                }
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetDir.absolutePath),
                null,
                null
            )

            Log.i(TAG, "Successfully created folder: ${targetDir.absolutePath}")
            Result.success(targetDir)
        } catch (e: Exception) {
            Log.e(TAG, "Error creating folder: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Save a text file in the specified folder (e.g. "Downloads", "Documents", or ALONE root).
     */
    fun saveTextFile(folderName: String = "", fileName: String, content: String): Result<File> {
        return try {
            val targetFolder = resolveTargetFolder(folderName)
            if (!targetFolder.exists()) {
                targetFolder.mkdirs()
            }

            val cleanFileName = if (fileName.contains(".")) fileName else "$fileName.txt"
            val targetFile = File(targetFolder, cleanFileName)

            FileOutputStream(targetFile).use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            // Trigger MediaScanner so file is indexed by Android file manager and apps immediately
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf("text/plain"),
                null
            )

            Log.i(TAG, "Saved text file to: ${targetFile.absolutePath} (${targetFile.length()} bytes)")
            Result.success(targetFile)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving text file: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Save an image bitmap to a file in the specified folder.
     */
    fun saveImageFile(
        folderName: String = "Images",
        fileName: String,
        bitmap: Bitmap,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
        quality: Int = 100
    ): Result<File> {
        return try {
            val root = getRootDirectory()
            val targetFolder = File(root, folderName.trim().trim('/', '\\')).also {
                if (!it.exists()) it.mkdirs()
            }

            val ext = if (format == Bitmap.CompressFormat.JPEG) "jpg" else "png"
            val cleanName = if (fileName.contains(".")) fileName else "$fileName.$ext"
            val targetFile = File(targetFolder, cleanName)

            FileOutputStream(targetFile).use { out ->
                bitmap.compress(format, quality, out)
                out.flush()
            }

            // Register in MediaScanner so it appears in device Gallery immediately
            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetFile.absolutePath),
                arrayOf(if (ext == "jpg") "image/jpeg" else "image/png"),
                null
            )

            Log.i(TAG, "Saved image file to: ${targetFile.absolutePath}")
            Result.success(targetFile)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving image: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Generates and saves a high-quality sample card image with ALONE branding, timestamp, and styling.
     */
    fun saveSampleImage(folderName: String = "Images", customName: String? = null): Result<File> {
        val width = 1080
        val height = 720
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Gradient Background (Deep Indigo -> Midnight Violet)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.parseColor("#0F172A"),
                Color.parseColor("#1E1B4B"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Inner Card Frame
        val cardRect = RectF(60f, 60f, (width - 60).toFloat(), (height - 60).toFloat())
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(cardRect, 32f, 32f, cardPaint)

        // Card Border Accent Gradient
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.parseColor("#38BDF8"),
                Color.parseColor("#818CF8"),
                Shader.TileMode.CLAMP
            )
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawRoundRect(cardRect, 32f, 32f, borderPaint)

        // Title text "✦ ALONE AI ASSISTANT"
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38BDF8")
            textSize = 52f
            isFakeBoldText = true
        }
        canvas.drawText("✦ ALONE AI SYSTEM", 120f, 180f, titlePaint)

        // Subtitle "Verified Storage & Image Capture"
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            textSize = 36f
            isFakeBoldText = true
        }
        canvas.drawText("Verified Storage & Media Vault", 120f, 250f, subPaint)

        // Decorative details
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 28f
        }
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        canvas.drawText("Generated: $timestamp", 120f, 330f, bodyPaint)
        canvas.drawText("File Manager & Storage Permission Active", 120f, 380f, bodyPaint)
        canvas.drawText("Resolution: ${width}x${height} px · Format: PNG", 120f, 430f, bodyPaint)

        // Status Badge Pill
        val badgeRect = RectF(120f, 500f, 480f, 570f)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#065F46")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(badgeRect, 20f, 20f, badgeBgPaint)

        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#34D399")
            textSize = 28f
            isFakeBoldText = true
        }
        canvas.drawText("● READY & VERIFIED", 150f, 545f, badgeTextPaint)

        val timeTag = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val name = customName ?: "alone_sample_$timeTag.png"
        return saveImageFile(folderName, name, bitmap)
    }

    /**
     * Lists files and folders inside the target directory (e.g. "Downloads", "Documents", or "ALONE").
     */
    fun listFiles(subFolder: String? = null): List<FileEntry> {
        val dir = resolveTargetFolder(subFolder)

        if (!dir.exists() || !dir.isDirectory) {
            return emptyList()
        }

        val entries = mutableListOf<FileEntry>()
        val files = dir.listFiles() ?: return emptyList()

        // Sort: Directories first, then files by last modified descending
        val sortedFiles = files.sortedWith(
            compareByDescending<File> { it.isDirectory }
                .thenByDescending { it.lastModified() }
        )

        for (file in sortedFiles) {
            val isDir = file.isDirectory
            val size = if (isDir) getFolderSize(file) else file.length()
            val ext = if (isDir) "dir" else file.extension.lowercase(Locale.getDefault())
            val date = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(file.lastModified()))

            entries.add(
                FileEntry(
                    name = file.name,
                    path = file.absolutePath,
                    isDirectory = isDir,
                    sizeBytes = size,
                    lastModified = file.lastModified(),
                    extension = ext,
                    formattedSize = if (isDir) "${file.list()?.size ?: 0} items" else formatSize(size),
                    formattedDate = date
                )
            )
        }

        return entries
    }

    /**
     * Search files recursively by name query in specified folder or mobile storage.
     */
    fun searchFiles(query: String, folderName: String? = null): List<FileEntry> {
        val root = resolveTargetFolder(folderName)
        val cleanQuery = query.trim().lowercase(Locale.getDefault())
        val results = mutableListOf<FileEntry>()

        fun walk(dir: File, depth: Int = 0) {
            if (depth > 4 || results.size >= 30) return
            val list = dir.listFiles() ?: return
            for (f in list) {
                if (f.name.lowercase(Locale.getDefault()).contains(cleanQuery)) {
                    val isDir = f.isDirectory
                    val size = if (isDir) 0L else f.length()
                    results.add(
                        FileEntry(
                            name = f.name,
                            path = f.absolutePath,
                            isDirectory = isDir,
                            sizeBytes = size,
                            lastModified = f.lastModified(),
                            extension = if (isDir) "dir" else f.extension.lowercase(Locale.getDefault()),
                            formattedSize = if (isDir) "Folder" else formatSize(size),
                            formattedDate = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(f.lastModified()))
                        )
                    )
                    if (results.size >= 30) return
                }
                if (f.isDirectory && !f.name.startsWith(".")) {
                    walk(f, depth + 1)
                }
            }
        }

        walk(root)
        return results
    }

    /**
     * Reads text content of a file specified by folder and file name.
     */
    fun readTextFileByName(folderName: String = "", fileName: String): Result<String> {
        return try {
            val folder = resolveTargetFolder(folderName)
            val file = if (fileName.contains(".")) {
                File(folder, fileName)
            } else {
                // Try exact or with .txt
                val exact = File(folder, fileName)
                if (exact.exists()) exact else File(folder, "$fileName.txt")
            }

            if (!file.exists()) {
                return Result.failure(Exception("File not found at: ${file.absolutePath}"))
            }
            Result.success(file.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun getFolderSize(dir: File): Long {
        var size: Long = 0
        try {
            dir.listFiles()?.forEach { file ->
                size += if (file.isDirectory) getFolderSize(file) else file.length()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error calculating folder size: ${e.message}")
        }
        return size
    }

    private fun formatSize(bytes: Long): String {
        return when {
            bytes >= 1024 * 1024 -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024 -> String.format(Locale.getDefault(), "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    /**
     * Reads text content of a file.
     */
    fun readTextFile(file: File): Result<String> {
        return try {
            val content = file.readText(Charsets.UTF_8)
            Result.success(content)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Delete a file or folder.
     */
    fun deleteEntry(file: File): Result<Boolean> {
        return try {
            val success = if (file.isDirectory) {
                file.deleteRecursively()
            } else {
                file.delete()
            }
            Result.success(success)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
